package com.ironlog.app.widget

/** Intent extra that carries what a widget tap asks the app to do. */
const val LAUNCH_EXTRA = "ironlog.launch"

/** What a tap on the home screen widget asks for. */
sealed interface LaunchRequest {
    fun encode(): String

    companion object {
        /** The request [encode] wrote, or null for anything else. */
        fun parse(value: String?): LaunchRequest? = when {
            value == null -> null
            value == "open" -> OpenRunning
            value == "quick" -> QuickStart
            value.startsWith("start:") -> value.removePrefix("start:").toLongOrNull()?.let { StartRoutine(it) }
            value.startsWith("workout:") -> value.removePrefix("workout:").toLongOrNull()?.let { OpenWorkout(it) }
            value == "stats" -> OpenStatistics
            value.startsWith("measure:") -> value.removePrefix("measure:").toLongOrNull()?.let { OpenMeasurement(it) }
            else -> null
        }
    }

    /** Show the workout that is running. */
    data object OpenRunning : LaunchRequest {
        override fun encode() = "open"
    }

    /** Start this routine (or show the workout already running). */
    data class StartRoutine(val id: Long) : LaunchRequest {
        override fun encode() = "start:$id"
    }

    /** Start an empty workout (or show the workout already running). */
    data object QuickStart : LaunchRequest {
        override fun encode() = "quick"
    }

    /** Show a finished workout. */
    data class OpenWorkout(val id: Long) : LaunchRequest {
        override fun encode() = "workout:$id"
    }

    /** Show the statistics screen. */
    data object OpenStatistics : LaunchRequest {
        override fun encode() = "stats"
    }

    /** Show one measurement's values and chart. */
    data class OpenMeasurement(val typeId: Long) : LaunchRequest {
        override fun encode() = "measure:$typeId"
    }
}
