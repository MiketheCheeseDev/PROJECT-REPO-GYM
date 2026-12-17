package com.ironlog.app.data.coach

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.backup.BackupManager
import com.ironlog.app.data.db.CoachMessageEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.photos.PhotoStore
import com.ironlog.app.data.model.RoutineDraft
import com.ironlog.app.data.repo.ExerciseRepository
import com.ironlog.app.data.repo.RoutineRepository
import com.ironlog.app.data.repo.WorkoutRepository
import com.ironlog.app.data.settings.SettingsRepository
import com.ironlog.app.domain.decodeRoutines
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneOffset

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CoachRepositoryTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var db: IronlogDatabase
    private val transport = FakeTransport()
    private val keys = MemoryKeyStore()
    private val now = Instant.parse("2026-12-16T12:00:00Z").toEpochMilli()
    private lateinit var coach: CoachRepository

    @Before fun setUp() {
        db = IronlogDatabase.inMemory(context)
        coach = CoachRepository(db, GeminiClient(transport, "https://example.test"), keys, SettingsRepository(context), clock = { now }, zone = ZoneOffset.UTC)
    }

    @After fun tearDown() = db.close()

    private fun body(index: Int = 0) = Json.parseToJsonElement(transport.requests[index].body!!).jsonObject

    private fun userTurns(index: Int = 0) = body(index)["contents"]!!.jsonArray
        .filter { it.jsonObject["role"]!!.jsonPrimitive.content == "user" }
        .map { it.jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content }

    @Test fun askWithoutKeyThrowsMissingKeyAndSendsNothing() = runBlocking {
        try {
            coach.ask("How am I doing?")
            fail("Expected MissingKey")
        } catch (e: CoachError.MissingKey) {
            // expected
        }
        assertTrue(transport.requests.isEmpty())
        assertTrue(coach.observeMessages().first().isEmpty())
    }

    @Test fun saveKeyTrimsWhitespace() = runBlocking {
        coach.saveKey("  abc\n")
        transport.reply(200, geminiAnswer("Fine."))
        coach.ask("Hi")
        assertEquals("abc", transport.requests.single().headers["x-goog-api-key"])
        assertTrue(coach.hasKey())
        coach.removeKey()
        assertEquals(false, coach.hasKey())
    }

    @Test fun askStoresQuestionAndAnswerWithTokens() = runBlocking {
        keys.key = "k"
        transport.reply(200, geminiAnswer("You did 3 workouts.", prompt = 900, candidates = 40, thoughts = 10))
        coach.ask("  How many workouts?  ")
        val messages = coach.observeMessages().first()
        assertEquals(listOf("user", "model"), messages.map { it.role })
        assertEquals("How many workouts?", messages[0].text)
        assertEquals("You did 3 workouts.", messages[1].text)
        assertEquals(900, messages[1].inputTokens)
        assertEquals(50, messages[1].outputTokens)
    }

    @Test fun summaryGoesIntoSystemInstruction() = runBlocking {
        keys.key = "k"
        val exercises = ExerciseRepository(db).apply { ensureSeeded() }
        val workouts = WorkoutRepository(db) { now - 86_400_000 }
        val id = workouts.startEmpty()
        val bench = exercises.observeAll().first().first { it.name == "Bench Press (Barbell)" }
        workouts.addExercises(id, listOf(bench.id))
        val set = workouts.getFull(id)!!.orderedExercises.single().orderedSets.first()
        workouts.updateSet(set.copy(weightKg = 80.0, reps = 8, done = true))
        workouts.finish(id)

        transport.reply(200, geminiAnswer("Ok."))
        coach.ask("How is my bench?")

        val system = body()["systemInstruction"]!!.jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(system, system.contains("Bench Press (Barbell)"))
        assertTrue(system, system.contains("80 kg × 8"))
    }

    @Test fun failedAskKeepsQuestionAndRetrySendsItOnce() = runBlocking {
        keys.key = "k"
        transport.fail()
        try {
            coach.ask("Q")
            fail("Expected Offline")
        } catch (e: CoachError.Offline) {
            // expected
        }
        assertEquals(listOf("user"), coach.observeMessages().first().map { it.role })

        transport.reply(200, geminiAnswer("A"))
        coach.retry()

        assertEquals(listOf("user", "model"), coach.observeMessages().first().map { it.role })
        assertEquals(listOf("Q"), userTurns(1))
    }

    @Test fun sendsAtMostLast20Messages() = runBlocking {
        keys.key = "k"
        val dao = db.coachDao()
        repeat(30) { i -> dao.insert(CoachMessageEntity(role = if (i % 2 == 0) "user" else "model", text = "m$i", createdAt = i.toLong())) }
        transport.reply(200, geminiAnswer("A"))
        coach.ask("new")

        val contents = body()["contents"]!!.jsonArray
        // The last 20 start with an answer (m11), which is dropped so the turns start with a question.
        assertEquals(19, contents.size)
        assertEquals("user", contents.first().jsonObject["role"]!!.jsonPrimitive.content)
        assertEquals("new", userTurns().last())
    }

    @Test fun usageThisMonthCountsOnlyThisMonth() = runBlocking {
        val dao = db.coachDao()
        val nov30 = Instant.parse("2026-11-30T10:00:00Z").toEpochMilli()
        val dec2 = Instant.parse("2026-12-02T10:00:00Z").toEpochMilli()
        dao.insert(CoachMessageEntity(role = "user", text = "q", createdAt = nov30))
        dao.insert(CoachMessageEntity(role = "model", text = "a", createdAt = nov30, inputTokens = 1000, outputTokens = 100))
        dao.insert(CoachMessageEntity(role = "user", text = "q", createdAt = dec2))
        dao.insert(CoachMessageEntity(role = "model", text = "a", createdAt = dec2, inputTokens = 2000, outputTokens = 200))
        assertEquals(CoachUsage(questions = 1, tokens = 2200), coach.usageThisMonth())
    }

    @Test fun conversationIsNotInTheBackup() = runBlocking {
        db.coachDao().insert(CoachMessageEntity(role = "user", text = "private-question-text", createdAt = 1))
        val manager = BackupManager(db, PhotoStore(context), context.cacheDir)
        val text = manager.encode(manager.createBackup())
        assertFalse(text.contains("private-question-text"))
    }

    @Test fun clearDeletesAllMessages() = runBlocking {
        db.coachDao().insert(CoachMessageEntity(role = "user", text = "q", createdAt = 1))
        coach.clear()
        assertTrue(coach.observeMessages().first().isEmpty())
    }

    private val routineJson = """
        {"message":"Two days for you.","routines":[{"name":"Upper A","notes":"Heavy","exercises":[
          {"exercise":"Bench Press (Barbell)","superset":"A","sets":4,"reps":8,"weightKg":80,"restSeconds":90},
          {"exercise":"Chest Dip","superset":"A","sets":3,"reps":12,"weightKg":null,"restSeconds":90},
          {"exercise":"Plank","superset":null,"sets":3,"reps":45,"weightKg":null,"restSeconds":60}]}]}
    """.trimIndent()

    private suspend fun built(): Long {
        keys.key = "k"
        ExerciseRepository(db).ensureSeeded()
        transport.reply(200, geminiAnswer(routineJson))
        coach.buildRoutines("4 days")
        return coach.observeMessages().first().last().id
    }

    @Test fun buildStoresRequestAndRoutines() = runBlocking {
        built()
        val messages = coach.observeMessages().first()
        assertEquals(listOf("Build a routine: 4 days", "Two days for you."), messages.map { it.text })
        val routine = decodeRoutines(messages[1].routines).single()
        assertEquals("Upper A", routine.name)
        assertEquals(listOf("Bench Press (Barbell)", "Chest Dip", "Plank"), routine.exercises.map { it.exercise })
        val config = body()["generationConfig"]!!.jsonObject
        assertEquals(16384, config["maxOutputTokens"]!!.jsonPrimitive.content.toInt())
        assertTrue(config["responseJsonSchema"].toString().contains("Bench Press (Barbell)"))
        assertEquals("Build a routine: 4 days", userTurns().last())
    }

    @Test fun blankRequestIsJustBuildARoutine() = runBlocking {
        keys.key = "k"
        ExerciseRepository(db).ensureSeeded()
        transport.reply(200, geminiAnswer(routineJson))
        coach.buildRoutines("   ")
        assertEquals("Build a routine", coach.observeMessages().first().first().text)
    }

    @Test fun retryOfARoutineRequestAsksForRoutines() = runBlocking {
        keys.key = "k"
        ExerciseRepository(db).ensureSeeded()
        transport.reply(503, "{}")
        try {
            coach.buildRoutines("4 days")
            fail("Expected Server")
        } catch (e: CoachError.Server) {
            // expected
        }
        transport.reply(200, geminiAnswer(routineJson))
        coach.retry()
        assertTrue(body(1)["generationConfig"]!!.jsonObject.containsKey("responseJsonSchema"))
        assertEquals(1, decodeRoutines(coach.observeMessages().first().last().routines).size)
    }

    @Test fun unreadableAnswerKeepsTheQuestion() = runBlocking {
        keys.key = "k"
        ExerciseRepository(db).ensureSeeded()
        transport.reply(200, geminiAnswer("Bench 4x8, then dips."))
        try {
            coach.buildRoutines("4 days")
            fail("Expected Server")
        } catch (e: CoachError.Server) {
            // expected
        }
        assertEquals(listOf("user"), coach.observeMessages().first().map { it.role })
    }

    @Test fun laterQuestionsSeeRoutinesAsText() = runBlocking {
        built()
        transport.reply(200, geminiAnswer("Looks fine."))
        coach.ask("Is it good?")
        val model = body(1)["contents"]!!.jsonArray
            .first { it.jsonObject["role"]!!.jsonPrimitive.content == "model" }
            .jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(model, model.startsWith("Two days for you."))
        assertTrue(model, model.contains("Bench Press (Barbell)  4 × 8  80 kg"))
        assertFalse(model, model.contains("{"))
        assertFalse(body(1)["generationConfig"]!!.jsonObject.containsKey("responseJsonSchema"))
    }

    @Test fun saveRoutineAddsItAtTheEndWithSupersets() = runBlocking {
        val routines = RoutineRepository(db)
        val old = routines.save(RoutineDraft(name = "Old"))
        val messageId = built()
        val id = coach.saveRoutine(messageId, 0)!!
        val saved = routines.get(id)!!
        assertTrue(saved.routine.position > routines.get(old)!!.routine.position)
        assertEquals("Upper A", saved.routine.name)
        assertEquals("Heavy", saved.routine.notes)
        val ex = saved.orderedExercises
        assertEquals(listOf("Bench Press (Barbell)", "Chest Dip", "Plank"), ex.map { it.exercise.name })
        assertTrue(ex[0].routineExercise.supersetId != null)
        assertEquals(ex[0].routineExercise.supersetId, ex[1].routineExercise.supersetId)
        assertNull(ex[2].routineExercise.supersetId)
        assertEquals(90, ex[0].routineExercise.restSeconds)
        assertEquals(List(4) { 80.0 to 8 }, ex[0].sets.sortedBy { it.position }.map { it.weightKg to it.reps })
        assertEquals(List(3) { null to 12 }, ex[1].sets.map { it.weightKg to it.reps })
        assertEquals(List(3) { 45 }, ex[2].sets.map { it.durationSec })
        assertNull(ex[2].sets.first().reps)
        assertEquals(id, decodeRoutines(coach.observeMessages().first().last().routines).single().savedAs)
    }

    /** Two taps on "Save routine" (or one before "Saved" shows) keep one copy. */
    @Test fun savingTwiceKeepsOneRoutine() = runBlocking {
        val messageId = built()
        val routines = RoutineRepository(db)
        val ids = coroutineScope { List(2) { async(Dispatchers.Default) { coach.saveRoutine(messageId, 0) } }.awaitAll() }
        assertEquals(ids[0], ids[1])
        assertEquals(ids[0], routines.observeAll().first().single { it.routine.name == "Upper A" }.routine.id)
        assertEquals(ids[0], coach.saveRoutine(messageId, 0))
        assertEquals(1, routines.observeAll().first().count { it.routine.name == "Upper A" })
        routines.delete(ids[0]!!)
        val again = coach.saveRoutine(messageId, 0)
        assertTrue(again != null && again != ids[0])
    }

    @Test fun saveFindsRenamedCaseAndSkipsMissing() = runBlocking {
        val messageId = built()
        val exercises = ExerciseRepository(db)
        val all = exercises.observeAll().first()
        exercises.update(all.first { it.name == "Chest Dip" }.copy(name = "chest dip"))
        exercises.delete(all.first { it.name == "Plank" })
        val saved = RoutineRepository(db).get(coach.saveRoutine(messageId, 0)!!)!!
        assertEquals(listOf("Bench Press (Barbell)", "chest dip"), saved.orderedExercises.map { it.exercise.name })
    }

    @Test fun saveWithNothingFoundReturnsNull() = runBlocking {
        val messageId = built()
        val exercises = ExerciseRepository(db)
        exercises.observeAll().first().filter { it.name in setOf("Bench Press (Barbell)", "Chest Dip", "Plank") }.forEach { exercises.delete(it) }
        assertNull(coach.saveRoutine(messageId, 0))
        assertTrue(RoutineRepository(db).observeAll().first().isEmpty())
    }

    @Test fun failingKeyStoreThrowsKeyNotSaved() = runBlocking {
        val broken = object : ApiKeyStore {
            override fun read(): String? = null
            override fun write(key: String?) = throw java.security.ProviderException("Keystore unavailable")
        }
        val c = CoachRepository(db, GeminiClient(transport, "https://example.test"), broken, SettingsRepository(context))
        try {
            c.saveKey("abc")
            fail("Expected KeyNotSaved")
        } catch (e: CoachError.KeyNotSaved) {
            // expected
        }
    }
}
