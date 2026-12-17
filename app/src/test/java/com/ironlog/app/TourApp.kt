package com.ironlog.app

import com.ironlog.app.data.coach.HttpResponse
import com.ironlog.app.data.coach.HttpTransport
import com.ironlog.app.data.coach.MemoryKeyStore
import com.ironlog.app.data.coach.geminiAnswer
import com.ironlog.app.health.FakeHealthGateway
import com.ironlog.app.health.HealthStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import java.io.File
import java.util.UUID

/**
 * The app for the screenshot tour and screen tests: the key lives in memory, Gemini is a canned
 * answer and Health Connect is [healthFake], never the internet or the phone's health data.
 */
class TourApp : IronlogApp() {
    val healthFake = FakeHealthGateway()

    override fun createContainer(): AppContainer = AppContainer(
        this,
        apiKeys = MemoryKeyStore(),
        healthGateway = healthFake,
        // A file of its own per app, so one test's switch does not carry into the next.
        healthStore = HealthStore(PreferenceDataStoreFactory.create { File(cacheDir, "health-${UUID.randomUUID()}.preferences_pb") }),
        transport = HttpTransport { request ->
            if (request.url.contains(":generateContent")) {
                HttpResponse(200, geminiAnswer(TourAnswer, prompt = 3_400, candidates = 260))
            } else {
                HttpResponse(200, TourModels)
            }
        },
    )
}

private val TourAnswer = """
    Solid progress over the last 12 weeks:

    - **Bench press** went from 70 kg to 80 kg for 8 reps. That is about 14% stronger, one small step almost every week.
    - **Squat** climbed from 95 kg to 105 kg for 5, with a leg day in 2 of every 3 weeks.
    - **Overhead press** is stuck at 42.5 kg for 8, 8, 7 since week one. Try 45 kg for 3 sets of 6 next time and build back up to 8.

    Meanwhile your body weight dropped 3 kg and your waist 3.5 cm, so you got stronger while getting lighter. If you want the squat goal of 140 kg in time, add a third set and keep adding 2.5 kg a week.
""".trimIndent()

private val TourModels = """
    {"models":[
      {"name":"models/gemini-3.8-flash","supportedGenerationMethods":["generateContent"]},
      {"name":"models/gemini-3.8-pro","supportedGenerationMethods":["generateContent"]}
    ]}
""".trimIndent()
