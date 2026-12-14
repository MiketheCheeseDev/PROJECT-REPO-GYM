package com.ironlog.app.data.model

/** Main muscle an exercise trains. Used for filtering and stats. */
enum class MuscleGroup(val label: String) {
    CHEST("Chest"),
    BACK("Back"),
    SHOULDERS("Shoulders"),
    BICEPS("Biceps"),
    TRICEPS("Triceps"),
    FOREARMS("Forearms"),
    QUADS("Quads"),
    HAMSTRINGS("Hamstrings"),
    GLUTES("Glutes"),
    CALVES("Calves"),
    CORE("Core"),
    FULL_BODY("Full body"),
    CARDIO("Cardio"),
    OTHER("Other"),
}

enum class Equipment(val label: String) {
    BARBELL("Barbell"),
    DUMBBELL("Dumbbell"),
    MACHINE("Machine"),
    CABLE("Cable"),
    BODYWEIGHT("Bodyweight"),
    KETTLEBELL("Kettlebell"),
    BAND("Band"),
    SMITH("Smith machine"),
    EZ_BAR("EZ bar"),
    OTHER("Other"),
}

/** Which numbers a set of this exercise records. */
enum class ExerciseType(val label: String) {
    WEIGHT_REPS("Weight & reps"),
    REPS_ONLY("Reps only"),
    DURATION("Duration"),
}

enum class SetType(val short: String, val label: String) {
    NORMAL("", "Normal"),
    WARMUP("W", "Warm-up"),
    DROP("D", "Drop set"),
    FAILURE("F", "Failure"),
    ;

    fun next(): SetType = entries[(ordinal + 1) % entries.size]
}

enum class WeightUnit(val label: String) { KG("kg"), LB("lb") }

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** Accent colors the user can pick in settings. */
enum class Accent(val label: String, val argb: Long) {
    ORANGE("Orange", 0xFFFF6B2C),
    BLUE("Blue", 0xFF3D8BFF),
    GREEN("Green", 0xFF22C17E),
    PURPLE("Purple", 0xFF9B6BFF),
    RED("Red", 0xFFFF4D5E),
    TEAL("Teal", 0xFF17BEBB),
    PINK("Pink", 0xFFFF5FA2),
    YELLOW("Yellow", 0xFFFFC233),
}
