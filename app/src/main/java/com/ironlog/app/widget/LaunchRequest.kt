package com.ironlog.app.widget

/** Intent extra that carries what a widget tap asks the app to do. */
const val LAUNCH_EXTRA = "ironlog.launch"

/** What a tap on the home screen widget asks for. */
sealed interface LaunchRequest {
    fun encode(): String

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
}
