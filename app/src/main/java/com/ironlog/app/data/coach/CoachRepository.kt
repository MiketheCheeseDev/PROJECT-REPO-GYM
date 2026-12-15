package com.ironlog.app.data.coach

import com.ironlog.app.data.db.CoachMessageEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.repo.GoalRepository
import com.ironlog.app.data.settings.Settings
import com.ironlog.app.data.settings.SettingsRepository
import com.ironlog.app.domain.CoachData
import com.ironlog.app.domain.LiftRank
import com.ironlog.app.domain.RankLift
import com.ironlog.app.domain.RankStandard
import com.ironlog.app.domain.coachSummary
import com.ironlog.app.domain.coachSystemText
import com.ironlog.app.domain.computeRecords
import com.ironlog.app.domain.latestBodyWeightKg
import com.ironlog.app.domain.rankLift
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class CoachUsage(val questions: Int, val tokens: Int)

/** Messages sent with each question, including it. */
private const val HistoryMessages = 20
const val CUT_OFF_NOTE = "(Answer cut off. Ask for the rest.)"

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

    fun observeMessages(): Flow<List<CoachMessageEntity>> = dao.observeAll()

    suspend fun hasKey(): Boolean = readKey() != null

    /** Saves the key without surrounding spaces or line breaks; a blank key removes it. */
    suspend fun saveKey(key: String) = withContext(Dispatchers.IO) { keys.write(key.trim().ifEmpty { null }) }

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
        val turns = turns(dao.all().takeLast(HistoryMessages))
        if (turns.lastOrNull()?.role != ChatRole.USER) return
        val current = settings.current()
        val reply = client.generate(key, current.coachModel, coachSystemText(summary(current)), turns)
        val text = if (reply.truncated) reply.text.trimEnd() + "\n\n" + CUT_OFF_NOTE else reply.text.trim()
        dao.insert(
            CoachMessageEntity(
                role = CoachMessageEntity.MODEL, text = text, createdAt = clock(),
                inputTokens = reply.inputTokens, outputTokens = reply.outputTokens,
            ),
        )
    }

    /**
     * Chat turns for the API: starting with a question, and with messages of the same role in a row
     * (a question that failed, then another) joined into one turn.
     */
    private fun turns(messages: List<CoachMessageEntity>): List<ChatTurn> {
        val out = mutableListOf<ChatTurn>()
        messages.dropWhile { it.role != CoachMessageEntity.USER }.forEach { m ->
            val role = if (m.role == CoachMessageEntity.USER) ChatRole.USER else ChatRole.MODEL
            val last = out.lastOrNull()
            if (last != null && last.role == role) out[out.lastIndex] = last.copy(text = last.text + "\n\n" + m.text)
            else out += ChatTurn(role, m.text)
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
