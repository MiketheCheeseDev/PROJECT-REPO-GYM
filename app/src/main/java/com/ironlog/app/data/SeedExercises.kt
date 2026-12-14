package com.ironlog.app.data

import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.model.Equipment
import com.ironlog.app.data.model.Equipment.BARBELL
import com.ironlog.app.data.model.Equipment.BODYWEIGHT
import com.ironlog.app.data.model.Equipment.CABLE
import com.ironlog.app.data.model.Equipment.DUMBBELL
import com.ironlog.app.data.model.Equipment.EZ_BAR
import com.ironlog.app.data.model.Equipment.KETTLEBELL
import com.ironlog.app.data.model.Equipment.MACHINE
import com.ironlog.app.data.model.Equipment.SMITH
import com.ironlog.app.data.model.ExerciseType
import com.ironlog.app.data.model.ExerciseType.DURATION
import com.ironlog.app.data.model.ExerciseType.REPS_ONLY
import com.ironlog.app.data.model.ExerciseType.WEIGHT_REPS
import com.ironlog.app.data.model.MuscleGroup
import com.ironlog.app.data.model.MuscleGroup.BACK
import com.ironlog.app.data.model.MuscleGroup.BICEPS
import com.ironlog.app.data.model.MuscleGroup.CALVES
import com.ironlog.app.data.model.MuscleGroup.CARDIO
import com.ironlog.app.data.model.MuscleGroup.CHEST
import com.ironlog.app.data.model.MuscleGroup.CORE
import com.ironlog.app.data.model.MuscleGroup.FOREARMS
import com.ironlog.app.data.model.MuscleGroup.FULL_BODY
import com.ironlog.app.data.model.MuscleGroup.GLUTES
import com.ironlog.app.data.model.MuscleGroup.HAMSTRINGS
import com.ironlog.app.data.model.MuscleGroup.QUADS
import com.ironlog.app.data.model.MuscleGroup.SHOULDERS
import com.ironlog.app.data.model.MuscleGroup.TRICEPS

/** Built-in exercises inserted on first start. Add or change lines here to change the library. */
object SeedExercises {
    private fun e(
        name: String,
        muscle: MuscleGroup,
        equipment: Equipment,
        type: ExerciseType = WEIGHT_REPS,
    ) = ExerciseEntity(name = name, muscle = muscle, equipment = equipment, type = type)

    private val base: List<ExerciseEntity> = listOf(
        // Chest
        e("Bench Press (Barbell)", CHEST, BARBELL),
        e("Incline Bench Press (Barbell)", CHEST, BARBELL),
        e("Decline Bench Press (Barbell)", CHEST, BARBELL),
        e("Bench Press (Dumbbell)", CHEST, DUMBBELL),
        e("Incline Bench Press (Dumbbell)", CHEST, DUMBBELL),
        e("Chest Fly (Dumbbell)", CHEST, DUMBBELL),
        e("Chest Fly (Machine)", CHEST, MACHINE),
        e("Cable Crossover", CHEST, CABLE),
        e("Chest Press (Machine)", CHEST, MACHINE),
        e("Bench Press (Smith Machine)", CHEST, SMITH),
        e("Push Up", CHEST, BODYWEIGHT, REPS_ONLY),
        e("Chest Dip", CHEST, BODYWEIGHT, REPS_ONLY),
        // Back
        e("Deadlift (Barbell)", BACK, BARBELL),
        e("Bent Over Row (Barbell)", BACK, BARBELL),
        e("Pendlay Row (Barbell)", BACK, BARBELL),
        e("T-Bar Row", BACK, BARBELL),
        e("Dumbbell Row", BACK, DUMBBELL),
        e("Lat Pulldown (Cable)", BACK, CABLE),
        e("Close Grip Lat Pulldown", BACK, CABLE),
        e("Seated Cable Row", BACK, CABLE),
        e("Seated Row (Machine)", BACK, MACHINE),
        e("Pull Up", BACK, BODYWEIGHT, REPS_ONLY),
        e("Weighted Pull Up", BACK, BODYWEIGHT),
        e("Chin Up", BACK, BODYWEIGHT, REPS_ONLY),
        e("Straight Arm Pulldown", BACK, CABLE),
        e("Back Extension", BACK, BODYWEIGHT, REPS_ONLY),
        e("Rack Pull", BACK, BARBELL),
        e("Shrug (Barbell)", BACK, BARBELL),
        e("Shrug (Dumbbell)", BACK, DUMBBELL),
        // Shoulders
        e("Overhead Press (Barbell)", SHOULDERS, BARBELL),
        e("Shoulder Press (Dumbbell)", SHOULDERS, DUMBBELL),
        e("Shoulder Press (Machine)", SHOULDERS, MACHINE),
        e("Arnold Press", SHOULDERS, DUMBBELL),
        e("Lateral Raise (Dumbbell)", SHOULDERS, DUMBBELL),
        e("Lateral Raise (Cable)", SHOULDERS, CABLE),
        e("Lateral Raise (Machine)", SHOULDERS, MACHINE),
        e("Front Raise (Dumbbell)", SHOULDERS, DUMBBELL),
        e("Rear Delt Fly (Dumbbell)", SHOULDERS, DUMBBELL),
        e("Reverse Fly (Machine)", SHOULDERS, MACHINE),
        e("Face Pull", SHOULDERS, CABLE),
        e("Upright Row (Barbell)", SHOULDERS, BARBELL),
        // Biceps
        e("Bicep Curl (Barbell)", BICEPS, BARBELL),
        e("Bicep Curl (Dumbbell)", BICEPS, DUMBBELL),
        e("Bicep Curl (Cable)", BICEPS, CABLE),
        e("EZ Bar Curl", BICEPS, EZ_BAR),
        e("Hammer Curl", BICEPS, DUMBBELL),
        e("Incline Curl (Dumbbell)", BICEPS, DUMBBELL),
        e("Preacher Curl (EZ Bar)", BICEPS, EZ_BAR),
        e("Preacher Curl (Machine)", BICEPS, MACHINE),
        e("Concentration Curl", BICEPS, DUMBBELL),
        // Triceps
        e("Triceps Pushdown (Cable)", TRICEPS, CABLE),
        e("Triceps Rope Pushdown", TRICEPS, CABLE),
        e("Overhead Triceps Extension (Cable)", TRICEPS, CABLE),
        e("Overhead Triceps Extension (Dumbbell)", TRICEPS, DUMBBELL),
        e("Skullcrusher (EZ Bar)", TRICEPS, EZ_BAR),
        e("Close Grip Bench Press", TRICEPS, BARBELL),
        e("Triceps Dip", TRICEPS, BODYWEIGHT, REPS_ONLY),
        e("Triceps Kickback", TRICEPS, DUMBBELL),
        // Forearms
        e("Wrist Curl (Barbell)", FOREARMS, BARBELL),
        e("Reverse Curl (EZ Bar)", FOREARMS, EZ_BAR),
        e("Farmer's Walk", FOREARMS, DUMBBELL, DURATION),
        e("Dead Hang", FOREARMS, BODYWEIGHT, DURATION),
        // Quads
        e("Squat (Barbell)", QUADS, BARBELL),
        e("Front Squat (Barbell)", QUADS, BARBELL),
        e("Squat (Smith Machine)", QUADS, SMITH),
        e("Hack Squat (Machine)", QUADS, MACHINE),
        e("Leg Press (Machine)", QUADS, MACHINE),
        e("Leg Extension (Machine)", QUADS, MACHINE),
        e("Goblet Squat", QUADS, DUMBBELL),
        e("Bulgarian Split Squat", QUADS, DUMBBELL),
        e("Walking Lunge (Dumbbell)", QUADS, DUMBBELL),
        e("Step Up (Dumbbell)", QUADS, DUMBBELL),
        // Hamstrings
        e("Romanian Deadlift (Barbell)", HAMSTRINGS, BARBELL),
        e("Romanian Deadlift (Dumbbell)", HAMSTRINGS, DUMBBELL),
        e("Lying Leg Curl (Machine)", HAMSTRINGS, MACHINE),
        e("Seated Leg Curl (Machine)", HAMSTRINGS, MACHINE),
        e("Good Morning (Barbell)", HAMSTRINGS, BARBELL),
        e("Nordic Hamstring Curl", HAMSTRINGS, BODYWEIGHT, REPS_ONLY),
        // Glutes
        e("Hip Thrust (Barbell)", GLUTES, BARBELL),
        e("Hip Thrust (Machine)", GLUTES, MACHINE),
        e("Glute Bridge", GLUTES, BODYWEIGHT, REPS_ONLY),
        e("Hip Abduction (Machine)", GLUTES, MACHINE),
        e("Hip Adduction (Machine)", GLUTES, MACHINE),
        e("Cable Kickback", GLUTES, CABLE),
        e("Sumo Deadlift (Barbell)", GLUTES, BARBELL),
        // Calves
        e("Standing Calf Raise (Machine)", CALVES, MACHINE),
        e("Seated Calf Raise (Machine)", CALVES, MACHINE),
        e("Calf Raise (Leg Press)", CALVES, MACHINE),
        // Core
        e("Plank", CORE, BODYWEIGHT, DURATION),
        e("Side Plank", CORE, BODYWEIGHT, DURATION),
        e("Crunch", CORE, BODYWEIGHT, REPS_ONLY),
        e("Cable Crunch", CORE, CABLE),
        e("Hanging Leg Raise", CORE, BODYWEIGHT, REPS_ONLY),
        e("Lying Leg Raise", CORE, BODYWEIGHT, REPS_ONLY),
        e("Ab Wheel Rollout", CORE, BODYWEIGHT, REPS_ONLY),
        e("Russian Twist", CORE, BODYWEIGHT, REPS_ONLY),
        e("Pallof Press", CORE, CABLE),
        // Full body / cardio
        e("Kettlebell Swing", FULL_BODY, KETTLEBELL),
        e("Clean and Press (Barbell)", FULL_BODY, BARBELL),
        e("Burpee", FULL_BODY, BODYWEIGHT, REPS_ONLY),
        e("Treadmill Run", CARDIO, Equipment.MACHINE, DURATION),
        e("Rowing Machine", CARDIO, Equipment.MACHINE, DURATION),
        e("Cycling (Stationary)", CARDIO, Equipment.MACHINE, DURATION),
        e("Stair Climber", CARDIO, Equipment.MACHINE, DURATION),
        e("Jump Rope", CARDIO, Equipment.OTHER, DURATION),
    )

    /**
     * Muscles that work along with the main one, by exercise name. Counted as half a set in the
     * statistics. Also used once to fill in built-in exercises of installs from before version 2.
     */
    val secondary: Map<String, List<MuscleGroup>> = mapOf(
        "Bench Press (Barbell)" to listOf(TRICEPS, SHOULDERS),
        "Incline Bench Press (Barbell)" to listOf(SHOULDERS, TRICEPS),
        "Decline Bench Press (Barbell)" to listOf(TRICEPS, SHOULDERS),
        "Bench Press (Dumbbell)" to listOf(TRICEPS, SHOULDERS),
        "Incline Bench Press (Dumbbell)" to listOf(SHOULDERS, TRICEPS),
        "Chest Fly (Dumbbell)" to listOf(SHOULDERS),
        "Chest Fly (Machine)" to listOf(SHOULDERS),
        "Cable Crossover" to listOf(SHOULDERS),
        "Chest Press (Machine)" to listOf(TRICEPS, SHOULDERS),
        "Bench Press (Smith Machine)" to listOf(TRICEPS, SHOULDERS),
        "Push Up" to listOf(TRICEPS, SHOULDERS, CORE),
        "Chest Dip" to listOf(TRICEPS, SHOULDERS),
        "Deadlift (Barbell)" to listOf(HAMSTRINGS, GLUTES, QUADS, FOREARMS),
        "Bent Over Row (Barbell)" to listOf(BICEPS, SHOULDERS),
        "Pendlay Row (Barbell)" to listOf(BICEPS, SHOULDERS),
        "T-Bar Row" to listOf(BICEPS, SHOULDERS),
        "Dumbbell Row" to listOf(BICEPS, SHOULDERS),
        "Lat Pulldown (Cable)" to listOf(BICEPS),
        "Close Grip Lat Pulldown" to listOf(BICEPS),
        "Seated Cable Row" to listOf(BICEPS, SHOULDERS),
        "Seated Row (Machine)" to listOf(BICEPS, SHOULDERS),
        "Pull Up" to listOf(BICEPS, FOREARMS),
        "Weighted Pull Up" to listOf(BICEPS, FOREARMS),
        "Chin Up" to listOf(BICEPS, FOREARMS),
        "Back Extension" to listOf(GLUTES, HAMSTRINGS),
        "Rack Pull" to listOf(GLUTES, HAMSTRINGS, FOREARMS),
        "Shrug (Barbell)" to listOf(FOREARMS),
        "Shrug (Dumbbell)" to listOf(FOREARMS),
        "Overhead Press (Barbell)" to listOf(TRICEPS, CORE),
        "Shoulder Press (Dumbbell)" to listOf(TRICEPS),
        "Shoulder Press (Machine)" to listOf(TRICEPS),
        "Arnold Press" to listOf(TRICEPS),
        "Front Raise (Dumbbell)" to listOf(CHEST),
        "Rear Delt Fly (Dumbbell)" to listOf(BACK),
        "Reverse Fly (Machine)" to listOf(BACK),
        "Face Pull" to listOf(BACK),
        "Upright Row (Barbell)" to listOf(BACK, BICEPS),
        "Bicep Curl (Barbell)" to listOf(FOREARMS),
        "Bicep Curl (Dumbbell)" to listOf(FOREARMS),
        "Bicep Curl (Cable)" to listOf(FOREARMS),
        "EZ Bar Curl" to listOf(FOREARMS),
        "Hammer Curl" to listOf(FOREARMS),
        "Incline Curl (Dumbbell)" to listOf(FOREARMS),
        "Preacher Curl (EZ Bar)" to listOf(FOREARMS),
        "Preacher Curl (Machine)" to listOf(FOREARMS),
        "Concentration Curl" to listOf(FOREARMS),
        "Close Grip Bench Press" to listOf(CHEST, SHOULDERS),
        "Triceps Dip" to listOf(CHEST, SHOULDERS),
        "Reverse Curl (EZ Bar)" to listOf(BICEPS),
        "Farmer's Walk" to listOf(BACK, CORE),
        "Dead Hang" to listOf(BACK),
        "Squat (Barbell)" to listOf(GLUTES, HAMSTRINGS, CORE),
        "Front Squat (Barbell)" to listOf(GLUTES, CORE),
        "Squat (Smith Machine)" to listOf(GLUTES, HAMSTRINGS),
        "Hack Squat (Machine)" to listOf(GLUTES),
        "Leg Press (Machine)" to listOf(GLUTES, HAMSTRINGS),
        "Goblet Squat" to listOf(GLUTES, CORE),
        "Bulgarian Split Squat" to listOf(GLUTES, HAMSTRINGS),
        "Walking Lunge (Dumbbell)" to listOf(GLUTES, HAMSTRINGS),
        "Step Up (Dumbbell)" to listOf(GLUTES),
        "Romanian Deadlift (Barbell)" to listOf(GLUTES, BACK),
        "Romanian Deadlift (Dumbbell)" to listOf(GLUTES, BACK),
        "Good Morning (Barbell)" to listOf(GLUTES, BACK),
        "Hip Thrust (Barbell)" to listOf(HAMSTRINGS),
        "Hip Thrust (Machine)" to listOf(HAMSTRINGS),
        "Glute Bridge" to listOf(HAMSTRINGS),
        "Cable Kickback" to listOf(HAMSTRINGS),
        "Sumo Deadlift (Barbell)" to listOf(QUADS, HAMSTRINGS, BACK),
        "Plank" to listOf(SHOULDERS),
        "Hanging Leg Raise" to listOf(FOREARMS),
        "Ab Wheel Rollout" to listOf(SHOULDERS, BACK),
        "Kettlebell Swing" to listOf(GLUTES, HAMSTRINGS, BACK, SHOULDERS),
        "Clean and Press (Barbell)" to listOf(SHOULDERS, QUADS, GLUTES, BACK),
        "Burpee" to listOf(CHEST, QUADS, SHOULDERS),
        "Rowing Machine" to listOf(BACK, QUADS),
    )

    val all: List<ExerciseEntity> = base.map { it.copy(secondaryMuscles = secondary[it.name].orEmpty()) }
}
