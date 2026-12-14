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

    val all: List<ExerciseEntity> = listOf(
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
}
