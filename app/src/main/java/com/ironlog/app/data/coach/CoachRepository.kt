package com.ironlog.app.data.coach

import com.ironlog.app.data.db.CoachMessageEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.DraftExercise
import com.ironlog.app.data.model.DraftSet
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.RoutineDraft
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.data.repo.GoalRepository
import com.ironlog.app.data.repo.RoutineRepository
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.data.settings.SettingsRepository
import com.ironlog.app.domain.CoachData
import com.ironlog.app.domain.LiftRank
import com.ironlog.app.domain.RankLift
import com.ironlog.app.domain.ROUTINE_INSTRUCTIONS
import com.ironlog.app.domain.RankStandard
import com.ironlog.app.domain.coachSummary
import com.ironlog.app.domain.coachSystemText
import com.ironlog.app.domain.computeRecords
import com.ironlog.app.domain.decodeRoutines
import com.ironlog.app.domain.encodeRoutines
import com.ironlog.app.domain.latestBodyWeightKg
import com.ironlog.app.domain.parseRoutines
import com.ironlog.app.domain.rankLift
import com.ironlog.app.domain.routineSchema
import com.ironlog.app.domain.routinesText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class CoachUsage(val questions: Int, val tokens: Int)

/** Messages sent with each question, including it. */
private const val HistoryMessages = 20
const val CUT_OFF_NOTE = "(Answer cut off. Ask for the rest.)"

/** The question a routine request is stored as, followed by ": " and what was asked for. */
const val ROUTINE_REQUEST = "Build a routine"

/** Room for up to 7 routines of JSON on top of the model's thinking. */
private const val RoutineOutputTokens = 16_384

private fun isRoutineRequest(text: String) = text == ROUTINE_REQUEST || text.startsWith("$ROUTINE_REQUEST: ")

/**
 * The coach: keeps the conversation on the phone and asks Gemini with the user's own key. Each
 * question rebuilds the training summary from the database, so the answer sees today's data.
 * Nothing is sent unless [ask] or [retry] is called.
 */
class CoachRepository(
    private val db: IronlogDatabase,
    private val client: GeminiClient,
    private val keys: ApiKeyStore,
    private val settings: SettingsRepository,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val dao = db.coachDao()
    private val goals = GoalRepository(db, clock, zone)
    private val routineRepository = RoutineRepository(db)
    private val saving = Mutex()

    fun observeMessages(): Flow<List<CoachMessageEntity>> = dao.observeAll()

    suspend fun hasKey(): Boolean = readKey() != null

    /**
     * Saves the key without surrounding spaces or line breaks; a blank key removes it. Throws
     * [CoachError.KeyNotSaved] when the phone cannot store it (the Keystore can fail on some phones).
     */
    suspend fun saveKey(key: String) = withContext(Dispatchers.IO) {
        try {
            keys.write(key.trim().ifEmpty { null })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw CoachError.KeyNotSaved
        }
    }

    suspend fun removeKey() = withContext(Dispatchers.IO) { keys.write(null) }

    private suspend fun readKey(): String? = withContext(Dispatchers.IO) { keys.read() }

    /** The text the next question would send after the instructions. */
    suspend fun summary(): String = summary(settings.current())

    /** Stores the question, then asks. On failure the question stays, so [retry] can send it again. */
    suspend fun ask(question: String) {
        val key = readKey() ?: throw CoachError.MissingKey
        dao.insert(CoachMessageEntity(role = CoachMessageEntity.USER, text = question.trim(), createdAt = clock()))
        answer(key)
    }

    /**
     * Stores "Build a routine: [request]" and asks for routines as JSON limited to the exercises in
     * the library. On failure the request stays, so [retry] asks for routines again.
     */
    suspend fun buildRoutines(request: String) {
        val key = readKey() ?: throw CoachError.MissingKey
        val text = request.trim().let { if (it.isEmpty()) ROUTINE_REQUEST else "$ROUTINE_REQUEST: $it" }
        dao.insert(CoachMessageEntity(role = CoachMessageEntity.USER, text = text, createdAt = clock()))
        answer(key)
    }

    /**
     * Saves routine [index] of answer [messageId] at the end of the routine list. Exercises are found
     * by name in any letter case; ones no longer in the library are left out. Returns the new
     * routine's id, or null when none of its exercises is found. A routine already saved and still
     * in the list is not saved twice (a double tap returns the same id).
     */
    suspend fun saveRoutine(messageId: Long, index: Int): Long? = saving.withLock {
        val message = dao.get(messageId) ?: return null
        val routines = decodeRoutines(message.routines)
        val plan = routines.getOrNull(index) ?: return null
        plan.savedAs?.let { if (routineRepository.get(it) != null) return it }
        val library = db.exerciseDao().getAll().associateBy { it.name.trim().lowercase() }
        val letters = mutableMapOf<String, Int>()
        var key = 0L
        val exercises = plan.exercises.mapNotNull { e ->
            val exercise = library[e.exercise.trim().lowercase()] ?: return@mapNotNull null
            DraftExercise(
                key = key++,
                exercise = exercise,
                restSeconds = e.restSeconds,
                supersetId = e.superset?.let { letters.getOrPut(it) { letters.size + 1 } },
                sets = List(e.sets) {
                    when (exercise.type) {
                        ExerciseType.DURATION -> DraftSet(key++, durationSec = e.reps)
                        ExerciseType.REPS_ONLY -> DraftSet(key++, reps = e.reps)
                        ExerciseType.WEIGHT_REPS -> DraftSet(key++, weightKg = e.weightKg, reps = e.reps)
                    }
                },
            )
        }
        if (exercises.isEmpty()) return null
        val id = routineRepository.save(RoutineDraft(name = plan.name, notes = plan.notes, exercises = exercises))
        val updated = routines.toMutableList().also { it[index] = plan.copy(savedAs = id) }
        dao.update(message.copy(routines = encodeRoutines(updated)))
        id
    }

    /** Asks again for the last unanswered question, without storing it twice. */
    suspend fun retry() {
        val key = readKey() ?: throw CoachError.MissingKey
        answer(key)
    }

    suspend fun clear() = dao.deleteAll()

    /** Questions answered and tokens used since the first of this month. */
    suspend fun usageThisMonth(): CoachUsage {
        val today = LocalDate.ofInstant(Instant.ofEpochMilli(clock()), zone)
        val from = today.withDayOfMonth(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val answers = dao.answersSince(from)
        return CoachUsage(answers.size, answers.sumOf { (it.inputTokens ?: 0) + (it.outputTokens ?: 0) })
    }

    suspend fun listModels(): List<String> = client.listModels(readKey() ?: throw CoachError.MissingKey)

    private suspend fun answer(key: String) {
        val messages = dao.all().takeLast(HistoryMessages)
        val current = settings.current()
        val library = db.exerciseDao().getAll()
        val turns = turns(messages, library, current.unit)
        if (turns.lastOrNull()?.role != ChatRole.USER) return
        val system = coachSystemText(summary(current))
        if (isRoutineRequest(messages.last().text)) {
            answerWithRoutines(key, current.coachModel, system, turns, library)
            return
        }
        val reply = client.generate(key, current.coachModel, system, turns)
        val text = if (reply.truncated) reply.text.trimEnd() + "\n\n" + CUT_OFF_NOTE else reply.text.trim()
        dao.insert(
            CoachMessageEntity(
                role = CoachMessageEntity.MODEL, text = text, createdAt = clock(),
                inputTokens = reply.inputTokens, outputTokens = reply.outputTokens,
            ),
        )
    }

    private suspend fun answerWithRoutines(key: String, model: String, system: String, turns: List<ChatTurn>, library: List<ExerciseEntity>) {
        val reply = client.generate(
            key, model, system + "\n\n" + ROUTINE_INSTRUCTIONS, turns,
            schema = routineSchema(library.map { it.name }), maxOutputTokens = RoutineOutputTokens,
        )
        val parsed = try {
            parseRoutines(reply.text, library)
        } catch (e: CoachError.Server) {
            if (reply.truncated) throw CoachError.Server(0, "The answer was cut off. Ask for fewer routines.") else throw e
        }
        dao.insert(
            CoachMessageEntity(
                role = CoachMessageEntity.MODEL, text = parsed.message, createdAt = clock(),
                inputTokens = reply.inputTokens, outputTokens = reply.outputTokens,
                routines = parsed.routines.takeIf { it.isNotEmpty() }?.let(::encodeRoutines),
            ),
        )
    }

    /**
     * Chat turns for the API: starting with a question, and with messages of the same role in a row
     * (a question that failed, then another) joined into one turn. Routines in an answer follow its
     * text as plain lines.
     */
    private fun turns(messages: List<CoachMessageEntity>, library: List<ExerciseEntity>, unit: WeightUnit): List<ChatTurn> {
        val out = mutableListOf<ChatTurn>()
        messages.dropWhile { it.role != CoachMessageEntity.USER }.forEach { m ->
            val role = if (m.role == CoachMessageEntity.USER) ChatRole.USER else ChatRole.MODEL
            val routines = decodeRoutines(m.routines)
            val text = if (routines.isEmpty()) m.text else m.text + "\n\n" + routinesText(routines, library, unit)
            val last = out.lastOrNull()
            if (last != null && last.role == role) out[out.lastIndex] = last.copy(text = last.text + "\n\n" + text)
            else out += ChatTurn(role, text)
        }
        return out
    }

    private suspend fun summary(s: Settings): String {
        val workouts = db.workoutDao().observeFinished().first()
        val types = db.bodyDao().observeTypes().first()
        val measurements = db.bodyDao().observeMeasurements().first()
        val data = CoachData(
            workouts = workouts,
            measurementTypes = types,
            measurements = measurements,
            goals = goals.observeProgress().first(),
            ranks = ranks(workouts, latestBodyWeightKg(types, measurements), s.rankStandard),
            routines = db.routineDao().observeAll().first(),
        )
        val today = LocalDate.ofInstant(Instant.ofEpochMilli(clock()), zone)
        return coachSummary(data, s.unit, today, zone)
    }

    /** Same numbers as the Ranks screen: best estimated 1RM of each lift against body weight. */
    private fun ranks(workouts: List<WorkoutWithExercises>, bodyWeightKg: Double?, standard: RankStandard?): List<LiftRank> {
        if (bodyWeightKg == null || standard == null) return emptyList()
        return RankLift.entries.map { lift ->
            val sets = workouts.flatMap { w -> w.exercises.filter { it.exercise.name == lift.exerciseName }.flatMap { it.sets } }
            rankLift(lift, computeRecords(sets).bestOneRepMaxKg, bodyWeightKg, standard)
        }
    }
}
