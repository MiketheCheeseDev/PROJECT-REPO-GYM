package com.ironlog.app.ui.theme

/**
 * Durations in milliseconds. Everything stays under 300 ms so motion never holds the user up, and
 * Compose scales it with the system's animator duration (so "Remove animations" turns it off).
 */
object Motion {
    /** Opening and closing a screen. */
    const val NAV = 280

    /** Switching between tabs. */
    const val TAB = 200

    /** Small state changes: a ticked set, a swapped button, a card growing. */
    const val SHORT = 200

    /** Charts drawing in. */
    const val CHART = 280

    /** Delay between cards that enter one after another. */
    const val STAGGER = 40
}
