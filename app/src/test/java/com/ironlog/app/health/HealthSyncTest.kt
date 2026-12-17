package com.ironlog.app.health

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.WorkoutEntity
import com.ironlog.app.data.repo.BodyRepository
import com.ironlog.app.data.repo.GoalRepository
import com.ironlog.app.data.photos.PhotoStore
import com.ironlog.app.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class HealthSyncTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val day = 86_400_000L
    private val base = Instant.parse("2026-12-01T18:00:00Z").toEpochMilli()
    private var now = base + 20 * day
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var db: IronlogDatabase
    private lateinit var body: BodyRepository
    private lateinit var store: HealthStore
    private lateinit var fake: FakeHealthGateway
    private lateinit var sync: HealthSync

    @Before fun setUp() {
        db = IronlogDatabase.inMemory(context)
        body = BodyRepository(db, PhotoStore(context))
        store = HealthStore(PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("health.preferences_pb").also { it.delete() } })
        fake = FakeHealthGateway()
        sync = HealthSync(fake, store, db, SettingsRepository(context), GoalRepository(db)) { now }
    }

    @After fun tearDown() {
        scope.cancel()
        db.close()
    }

    private suspend fun finished(name: String, start: Long): Long =
        db.workoutDao().insertWorkout(WorkoutEntity(name = name, startedAt = start, endedAt = start + 3_600_000))

    private suspend fun enable() = sync.setEnabled(true)

    private suspend fun bodyWeightType(name: String = "Body weight", unit: String = "kg"): Long {
        body.addTypes(listOf(name to unit))
        return body.observeTypes().first().last().id
    }

    private fun reading(at: Long, value: Double, own: Boolean = false) = Reading(Instant.ofEpochMilli(at), value, own)

    @Test fun firstSyncSendsAllFinishedWorkoutsNotTheRunningOne() = runBlocking {
        val a = finished("Push day", base)
        val b = finished("Pull day", base + day)
        db.workoutDao().insertWorkout(WorkoutEntity(name = "Leg day", startedAt = base + 2 * day))
        enable()
        val out = sync.sync()
        assertEquals(setOf("workout-$a", "workout-$b"), fake.sessions.keys)
        assertEquals("Pull day", fake.sessions.getValue("workout-$b").title)
        assertEquals(2, out.sentWorkouts)
        assertNull(out.error)
        assertEquals(now, store.current().lastSyncAt)
    }

    @Test fun secondSyncSendsOnlyNewOnes() = runBlocking {
        finished("Push day", base)
        enable()
        sync.sync()
        val c = finished("Pull day", base + day)
        fake.sessions.clear()
        val out = sync.sync()
        assertEquals(setOf("workout-$c"), fake.sessions.keys)
        assertEquals(1, out.sentWorkouts)
    }

    @Test fun deletedWorkoutIsRemoved() = runBlocking {
        val a = finished("Push day", base)
        val b = finished("Pull day", base + day)
        enable()
        sync.sync()
        db.workoutDao().deleteWorkout(a)
        val out = sync.sync()
        assertEquals(setOf("workout-$b"), fake.sessions.keys)
        assertEquals(1, out.removed)
    }

    @Test fun deletedWeightAndDeletedTypeAreRemoved() = runBlocking {
        val type = bodyWeightType()
        body.log(mapOf(type to 81.0), base)
        body.log(mapOf(type to 80.0), base + day)
        enable()
        sync.sync()
        assertEquals(2, fake.weights.size)
        val first = body.observeMeasurements(type).first().first()
        body.deleteMeasurement(first.id)
        sync.sync()
        assertEquals(setOf("weight-${body.observeMeasurements(type).first().single().id}"), fake.weights.keys)
        body.deleteType(type)
        sync.sync()
        assertTrue(fake.weights.isEmpty())
        assertTrue(store.current().written.isEmpty())
    }

    @Test fun weightsInLbAreSentInKg() = runBlocking {
        val type = bodyWeightType(unit = "lb")
        body.log(mapOf(type to 176.37), base)
        enable()
        sync.sync()
        assertEquals(80.0, fake.weights.values.single().kg, 0.01)
    }

    @Test fun editedWeightIsResentWithHigherVersion() = runBlocking {
        val type = bodyWeightType()
        body.log(mapOf(type to 80.0), base)
        body.log(mapOf(type to 79.0), base + day)
        enable()
        sync.sync()
        val edited = body.observeMeasurements(type).first().first()
        val firstVersion = fake.weights.getValue("weight-${edited.id}").version
        body.updateMeasurement(edited.copy(value = 80.5))
        now += 60_000
        val out = sync.sync()
        val sent = fake.weights.getValue("weight-${edited.id}")
        assertEquals(80.5, sent.kg, 0.0)
        assertTrue(sent.version > firstVersion)
        assertEquals(1, out.sentWeights)
    }

    @Test fun exerciseAllowedLaterSendsEverything() = runBlocking {
        finished("Push day", base)
        finished("Pull day", base + day)
        fake.allowed = setOf(HealthAccess.WRITE_WEIGHT, HealthAccess.READ_WEIGHT)
        enable()
        sync.sync()
        assertTrue(fake.sessions.isEmpty())
        fake.allowed = HealthAccess.entries.toSet()
        sync.sync()
        assertEquals(2, fake.sessions.size)
    }

    @Test fun importCreatesTypesConvertsUnitsAndSkipsDuplicatesAndOwn() = runBlocking {
        val type = bodyWeightType(name = "body weight", unit = "lb")
        fake.weightReadings += listOf(reading(base, 80.0), reading(base, 80.0), reading(base + day, 81.0, own = true))
        fake.bodyFatReadings += reading(base, 18.5)
        enable()
        val out = sync.sync()
        val weights = body.observeMeasurements(type).first()
        assertEquals(listOf(176.37), weights.map { it.value })
        assertTrue(weights.single().fromHealth)
        val fat = body.observeTypes().first().single { it.name == "Body fat" }
        assertEquals("%", fat.unit)
        assertEquals(listOf(18.5), body.observeMeasurements(fat.id).first().map { it.value })
        assertEquals(2, out.imported)

        sync.sync()
        assertEquals(1, body.observeMeasurements(type).first().size)
        assertEquals(1, body.observeMeasurements(fat.id).first().size)
    }

    @Test fun importedReadingsAreNotSentBack() = runBlocking {
        bodyWeightType()
        fake.weightReadings += reading(base, 80.0)
        enable()
        sync.sync()
        sync.sync()
        assertTrue(fake.weights.isEmpty())
    }

    /** Health Connect lets an app read others' data only from 30 days before its first grant; older is an error. */
    @Test fun readWindowStartsBeforeFirstSwitchOnThenTwoDaysBeforeLastRead() = runBlocking {
        enable()
        sync.sync()
        val first = now
        now += day
        sync.sync()
        assertEquals(
            listOf(Instant.ofEpochMilli(first).minus(Duration.ofDays(29)), Instant.ofEpochMilli(first).minus(Duration.ofDays(2))),
            fake.readSince,
        )
    }

    @Test fun switchingOffAndOnKeepsTheFirstWindow() = runBlocking {
        val first = now
        enable()
        sync.setEnabled(false)
        now += 40 * day
        enable()
        sync.sync()
        assertEquals(listOf(Instant.ofEpochMilli(first).minus(Duration.ofDays(29))), fake.readSince)
    }

    @Test fun failureRecordsErrorAndRetriesNextTime() = runBlocking {
        finished("Push day", base)
        finished("Pull day", base + day)
        enable()
        fake.failOn = "writeSessions"
        val failed = sync.sync()
        assertNotNull(failed.error)
        assertNotNull(store.current().lastError)
        assertNull(store.current().lastSyncAt)
        assertTrue(fake.sessions.isEmpty())
        fake.failOn = null
        val out = sync.sync()
        assertEquals(2, fake.sessions.size)
        assertNull(out.error)
        assertNull(store.current().lastError)
    }

    @Test fun syncIfDueWaitsFifteenMinutes() = runBlocking {
        enable()
        sync.syncIfDue()
        assertNotNull(store.current().lastSyncAt)
        val id = finished("Push day", base)
        now += 10 * 60_000
        sync.syncIfDue()
        assertTrue(fake.sessions.isEmpty())
        now += 6 * 60_000
        sync.syncIfDue()
        assertEquals(setOf("workout-$id"), fake.sessions.keys)
    }

    @Test fun disabledDoesNothing() = runBlocking {
        finished("Push day", base)
        fake.weightReadings += reading(base, 80.0)
        sync.sync()
        sync.syncIfDue()
        assertTrue(fake.sessions.isEmpty())
        assertTrue(fake.readSince.isEmpty())
        assertNull(store.current().lastSyncAt)
    }

    @Test fun finishingAWorkoutSyncsWhileEnabled() = runBlocking {
        enable()
        sync.start(scope, debounceMs = 50)
        delay(200)
        val id = finished("Push day", base)
        repeat(100) {
            if (fake.sessions.isNotEmpty()) return@repeat
            delay(20)
        }
        assertEquals(setOf("workout-$id"), fake.sessions.keys)
    }
}
