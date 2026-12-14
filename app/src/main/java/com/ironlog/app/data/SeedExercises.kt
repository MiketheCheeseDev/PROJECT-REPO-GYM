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
import com.ironlog.app.data.model.MuscleGroup.ABS
import com.ironlog.app.data.model.MuscleGroup.ADDUCTORS
import com.ironlog.app.data.model.MuscleGroup.BICEPS
import com.ironlog.app.data.model.MuscleGroup.CALVES
import com.ironlog.app.data.model.MuscleGroup.CARDIO
import com.ironlog.app.data.model.MuscleGroup.CHEST
import com.ironlog.app.data.model.MuscleGroup.FOREARMS
import com.ironlog.app.data.model.MuscleGroup.FRONT_DELTS
import com.ironlog.app.data.model.MuscleGroup.FULL_BODY
import com.ironlog.app.data.model.MuscleGroup.GLUTES
import com.ironlog.app.data.model.MuscleGroup.HAMSTRINGS
import com.ironlog.app.data.model.MuscleGroup.LATS
import com.ironlog.app.data.model.MuscleGroup.LOWER_BACK
import com.ironlog.app.data.model.MuscleGroup.OBLIQUES
import com.ironlog.app.data.model.MuscleGroup.QUADS
import com.ironlog.app.data.model.MuscleGroup.REAR_DELTS
import com.ironlog.app.data.model.MuscleGroup.SIDE_DELTS
import com.ironlog.app.data.model.MuscleGroup.TRAPS
import com.ironlog.app.data.model.MuscleGroup.TRICEPS
import com.ironlog.app.data.model.MuscleGroup.UPPER_BACK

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
        e("Deadlift (Barbell)", LOWER_BACK, BARBELL),
        e("Bent Over Row (Barbell)", UPPER_BACK, BARBELL),
        e("Pendlay Row (Barbell)", UPPER_BACK, BARBELL),
        e("T-Bar Row", UPPER_BACK, BARBELL),
        e("Dumbbell Row", UPPER_BACK, DUMBBELL),
        e("Lat Pulldown (Cable)", LATS, CABLE),
        e("Close Grip Lat Pulldown", LATS, CABLE),
        e("Seated Cable Row", UPPER_BACK, CABLE),
        e("Seated Row (Machine)", UPPER_BACK, MACHINE),
        e("Pull Up", LATS, BODYWEIGHT, REPS_ONLY),
        e("Weighted Pull Up", LATS, BODYWEIGHT),
        e("Chin Up", LATS, BODYWEIGHT, REPS_ONLY),
        e("Straight Arm Pulldown", LATS, CABLE),
        e("Back Extension", LOWER_BACK, BODYWEIGHT, REPS_ONLY),
        e("Rack Pull", LOWER_BACK, BARBELL),
        e("Shrug (Barbell)", TRAPS, BARBELL),
        e("Shrug (Dumbbell)", TRAPS, DUMBBELL),
        // Shoulders
        e("Overhead Press (Barbell)", FRONT_DELTS, BARBELL),
        e("Shoulder Press (Dumbbell)", FRONT_DELTS, DUMBBELL),
        e("Shoulder Press (Machine)", FRONT_DELTS, MACHINE),
        e("Arnold Press", FRONT_DELTS, DUMBBELL),
        e("Lateral Raise (Dumbbell)", SIDE_DELTS, DUMBBELL),
        e("Lateral Raise (Cable)", SIDE_DELTS, CABLE),
        e("Lateral Raise (Machine)", SIDE_DELTS, MACHINE),
        e("Front Raise (Dumbbell)", FRONT_DELTS, DUMBBELL),
        e("Rear Delt Fly (Dumbbell)", REAR_DELTS, DUMBBELL),
        e("Reverse Fly (Machine)", REAR_DELTS, MACHINE),
        e("Face Pull", REAR_DELTS, CABLE),
        e("Upright Row (Barbell)", SIDE_DELTS, BARBELL),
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
        e("Hip Adduction (Machine)", ADDUCTORS, MACHINE),
        e("Cable Kickback", GLUTES, CABLE),
        e("Sumo Deadlift (Barbell)", GLUTES, BARBELL),
        // Calves
        e("Standing Calf Raise (Machine)", CALVES, MACHINE),
        e("Seated Calf Raise (Machine)", CALVES, MACHINE),
        e("Calf Raise (Leg Press)", CALVES, MACHINE),
        // Core
        e("Plank", ABS, BODYWEIGHT, DURATION),
        e("Side Plank", OBLIQUES, BODYWEIGHT, DURATION),
        e("Crunch", ABS, BODYWEIGHT, REPS_ONLY),
        e("Cable Crunch", ABS, CABLE),
        e("Hanging Leg Raise", ABS, BODYWEIGHT, REPS_ONLY),
        e("Lying Leg Raise", ABS, BODYWEIGHT, REPS_ONLY),
        e("Ab Wheel Rollout", ABS, BODYWEIGHT, REPS_ONLY),
        e("Russian Twist", OBLIQUES, BODYWEIGHT, REPS_ONLY),
        e("Pallof Press", OBLIQUES, CABLE),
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
     * statistics. Built-in exercises of older installs get these, and the main muscles above, once
     * per seed version (see ExerciseRepository.applySeedUpdates).
     */
    val secondary: Map<String, List<MuscleGroup>> = mapOf(
        "Bench Press (Barbell)" to listOf(TRICEPS, FRONT_DELTS),
        "Incline Bench Press (Barbell)" to listOf(FRONT_DELTS, TRICEPS),
        "Decline Bench Press (Barbell)" to listOf(TRICEPS, FRONT_DELTS),
        "Bench Press (Dumbbell)" to listOf(TRICEPS, FRONT_DELTS),
        "Incline Bench Press (Dumbbell)" to listOf(FRONT_DELTS, TRICEPS),
        "Chest Fly (Dumbbell)" to listOf(FRONT_DELTS),
        "Chest Fly (Machine)" to listOf(FRONT_DELTS),
        "Cable Crossover" to listOf(FRONT_DELTS),
        "Chest Press (Machine)" to listOf(TRICEPS, FRONT_DELTS),
        "Bench Press (Smith Machine)" to listOf(TRICEPS, FRONT_DELTS),
        "Push Up" to listOf(TRICEPS, FRONT_DELTS, ABS),
        "Chest Dip" to listOf(TRICEPS, FRONT_DELTS),
        "Deadlift (Barbell)" to listOf(GLUTES, HAMSTRINGS, TRAPS, FOREARMS, QUADS),
        "Bent Over Row (Barbell)" to listOf(LATS, REAR_DELTS, BICEPS),
        "Pendlay Row (Barbell)" to listOf(LATS, REAR_DELTS, BICEPS),
        "T-Bar Row" to listOf(LATS, REAR_DELTS, BICEPS),
        "Dumbbell Row" to listOf(LATS, REAR_DELTS, BICEPS),
        "Lat Pulldown (Cable)" to listOf(BICEPS, UPPER_BACK),
        "Close Grip Lat Pulldown" to listOf(BICEPS, UPPER_BACK),
        "Seated Cable Row" to listOf(LATS, REAR_DELTS, BICEPS),
        "Seated Row (Machine)" to listOf(LATS, REAR_DELTS, BICEPS),
        "Pull Up" to listOf(BICEPS, UPPER_BACK, FOREARMS),
        "Weighted Pull Up" to listOf(BICEPS, UPPER_BACK, FOREARMS),
        "Chin Up" to listOf(BICEPS, UPPER_BACK, FOREARMS),
        "Back Extension" to listOf(GLUTES, HAMSTRINGS),
        "Rack Pull" to listOf(TRAPS, GLUTES, HAMSTRINGS, FOREARMS),
        "Shrug (Barbell)" to listOf(FOREARMS),
        "Shrug (Dumbbell)" to listOf(FOREARMS),
        "Overhead Press (Barbell)" to listOf(SIDE_DELTS, TRICEPS),
        "Shoulder Press (Dumbbell)" to listOf(SIDE_DELTS, TRICEPS),
        "Shoulder Press (Machine)" to listOf(SIDE_DELTS, TRICEPS),
        "Arnold Press" to listOf(SIDE_DELTS, TRICEPS),
        "Front Raise (Dumbbell)" to listOf(CHEST),
        "Rear Delt Fly (Dumbbell)" to listOf(UPPER_BACK),
        "Reverse Fly (Machine)" to listOf(UPPER_BACK),
        "Face Pull" to listOf(UPPER_BACK, TRAPS),
        "Upright Row (Barbell)" to listOf(TRAPS, BICEPS),
        "Bicep Curl (Barbell)" to listOf(FOREARMS),
        "Bicep Curl (Dumbbell)" to listOf(FOREARMS),
        "Bicep Curl (Cable)" to listOf(FOREARMS),
        "EZ Bar Curl" to listOf(FOREARMS),
        "Hammer Curl" to listOf(FOREARMS),
        "Incline Curl (Dumbbell)" to listOf(FOREARMS),
        "Preacher Curl (EZ Bar)" to listOf(FOREARMS),
        "Preacher Curl (Machine)" to listOf(FOREARMS),
        "Concentration Curl" to listOf(FOREARMS),
        "Close Grip Bench Press" to listOf(CHEST, FRONT_DELTS),
        "Triceps Dip" to listOf(CHEST, FRONT_DELTS),
        "Reverse Curl (EZ Bar)" to listOf(BICEPS),
        "Farmer's Walk" to listOf(TRAPS, ABS),
        "Dead Hang" to listOf(LATS),
        "Squat (Barbell)" to listOf(GLUTES, ADDUCTORS, LOWER_BACK),
        "Front Squat (Barbell)" to listOf(GLUTES, ABS),
        "Squat (Smith Machine)" to listOf(GLUTES, ADDUCTORS),
        "Hack Squat (Machine)" to listOf(GLUTES),
        "Leg Press (Machine)" to listOf(GLUTES, ADDUCTORS),
        "Goblet Squat" to listOf(GLUTES, ADDUCTORS, ABS),
        "Bulgarian Split Squat" to listOf(GLUTES, ADDUCTORS),
        "Walking Lunge (Dumbbell)" to listOf(GLUTES, ADDUCTORS),
        "Step Up (Dumbbell)" to listOf(GLUTES),
        "Romanian Deadlift (Barbell)" to listOf(GLUTES, LOWER_BACK),
        "Romanian Deadlift (Dumbbell)" to listOf(GLUTES, LOWER_BACK),
        "Good Morning (Barbell)" to listOf(GLUTES, LOWER_BACK),
        "Hip Thrust (Barbell)" to listOf(HAMSTRINGS),
        "Hip Thrust (Machine)" to listOf(HAMSTRINGS),
        "Glute Bridge" to listOf(HAMSTRINGS),
        "Cable Kickback" to listOf(HAMSTRINGS),
        "Sumo Deadlift (Barbell)" to listOf(QUADS, ADDUCTORS, HAMSTRINGS, LOWER_BACK),
        "Plank" to listOf(OBLIQUES),
        "Side Plank" to listOf(ABS),
        "Hanging Leg Raise" to listOf(FOREARMS),
        "Ab Wheel Rollout" to listOf(LATS, FRONT_DELTS),
        "Russian Twist" to listOf(ABS),
        "Pallof Press" to listOf(ABS),
        "Kettlebell Swing" to listOf(GLUTES, HAMSTRINGS, LOWER_BACK),
        "Clean and Press (Barbell)" to listOf(FRONT_DELTS, QUADS, GLUTES, TRAPS),
        "Burpee" to listOf(CHEST, QUADS, FRONT_DELTS),
        "Rowing Machine" to listOf(LATS, QUADS),
    )

    val all: List<ExerciseEntity> = base.map { it.copy(secondaryMuscles = secondary[it.name].orEmpty()) }
}
