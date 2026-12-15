package com.ironlog.app.data.coach

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.backup.BackupManager
import com.ironlog.app.data.db.CoachMessageEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.photos.PhotoStore
import com.ironlog.app.data.repo.ExerciseRepository
import com.ironlog.app.data.repo.WorkoutRepository
import com.ironlog.app.data.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
