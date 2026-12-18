package com.ironlog.app.ui

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ironlog.app.AppContainer
import com.ironlog.app.data.coach.HttpResponse
import com.ironlog.app.data.coach.HttpTransport
import com.ironlog.app.data.coach.MemoryKeyStore
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.model.WeightUnit
import com.ironlog.app.ui.profile.HistoryRead
import com.ironlog.app.ui.profile.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Settings reads the file the person picks, shows what it holds, and imports it on their yes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class HistoryImportSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var c: AppContainer

    @Before fun setUp() {
        c = AppContainer(context, database = IronlogDatabase.inMemory(context), apiKeys = MemoryKeyStore(), transport = HttpTransport { HttpResponse(500, "") })
        runBlocking { c.exercises.ensureSeeded() }
    }

    @After fun tearDown() = c.database.close()

    private fun file(text: String): Uri = Uri.fromFile(File(context.cacheDir, "export-${text.hashCode()}.csv").apply { writeText(text) })

    private val hevy = "title,start_time,end_time,description,exercise_title,superset_id,exercise_notes,set_index,set_type,weight_kg,reps,distance_km,duration_seconds,rpe\n" +
        "Push,\"26 Mar 2024, 07:45\",\"26 Mar 2024, 08:50\",,Bench Press (Barbell),,,0,normal,80,8,,,\n"

    @Test fun readsPreviewsAndImports() = runBlocking {
        val vm = SettingsViewModel(c)
        val read = vm.readHistory(context, file(hevy), WeightUnit.KG) as HistoryRead.Ready
        assertEquals(1, read.preview.workouts)
        assertEquals("Imported 1 workout from Hevy", vm.importHistory(read.history))
        assertEquals(1, c.workouts.observeFinished().first().size)
        val again = vm.readHistory(context, file(hevy), WeightUnit.KG) as HistoryRead.Failed
        assertEquals("Nothing new to import: the 1 workout in the file is already here", again.message)
    }

    @Test fun refusesOtherFiles() = runBlocking {
        val read = SettingsViewModel(c).readHistory(context, file("a,b\n1,2\n"), WeightUnit.KG) as HistoryRead.Failed
        assertEquals("This is not a workout export from Hevy or Strong", read.message)
    }
}
