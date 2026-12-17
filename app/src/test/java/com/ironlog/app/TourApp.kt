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
            if (request.url.contains(":generateContent") && request.body.orEmpty().contains("responseJsonSchema")) {
                HttpResponse(200, geminiAnswer(TourRoutines, prompt = 5_100, candidates = 900))
            } else if (request.url.contains(":generateContent")) {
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

private val TourRoutines = """
    {"message":"Two upper and two lower days fit your four days and keep your bench and squat moving. Overhead press drops to 40 kg so you can build back to 8 reps.",
     "routines":[
      {"name":"Upper A","notes":"Heavy presses first, then rows and arms.","exercises":[
        {"exercise":"Bench Press (Barbell)","superset":null,"sets":4,"reps":8,"weightKg":80,"restSeconds":150},
        {"exercise":"Bent Over Row (Barbell)","superset":null,"sets":4,"reps":8,"weightKg":70,"restSeconds":120},
        {"exercise":"Overhead Press (Barbell)","superset":null,"sets":3,"reps":8,"weightKg":40,"restSeconds":120},
        {"exercise":"Bicep Curl (Dumbbell)","superset":"A","sets":3,"reps":12,"weightKg":14,"restSeconds":60},
        {"exercise":"Triceps Rope Pushdown","superset":"A","sets":3,"reps":12,"weightKg":25,"restSeconds":60}]},
      {"name":"Lower A","notes":"Squat heavy, hinge light.","exercises":[
        {"exercise":"Squat (Barbell)","superset":null,"sets":4,"reps":5,"weightKg":105,"restSeconds":180},
        {"exercise":"Romanian Deadlift (Barbell)","superset":null,"sets":3,"reps":8,"weightKg":80,"restSeconds":120},
        {"exercise":"Walking Lunge (Dumbbell)","superset":null,"sets":3,"reps":10,"weightKg":16,"restSeconds":90},
        {"exercise":"Plank","superset":null,"sets":3,"reps":45,"weightKg":null,"restSeconds":60}]}]}
""".trimIndent()

private val TourModels = """
    {"models":[
      {"name":"models/gemini-3.8-flash","supportedGenerationMethods":["generateContent"]},
      {"name":"models/gemini-3.8-pro","supportedGenerationMethods":["generateContent"]}
    ]}
""".trimIndent()
