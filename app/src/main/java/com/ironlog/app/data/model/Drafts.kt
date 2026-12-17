package com.ironlog.app.data.model

import com.ironlog.app.data.db.ExerciseEntity

/** Editable copy of a routine while the routine editor is open. Keys are local and only keep list items apart. */
data class RoutineDraft(
    val id: Long? = null,
    val name: String = "",
    val notes: String = "",
    val exercises: List<DraftExercise> = emptyList(),
)

data class DraftExercise(
    val key: Long,
    val exercise: ExerciseEntity,
    val notes: String = "",
    val restSeconds: Int? = null,
    val sets: List<DraftSet> = emptyList(),
    val supersetId: Int? = null,
)

data class DraftSet(
    val key: Long,
    val type: SetType = SetType.NORMAL,
    val weightKg: Double? = null,
    val reps: Int? = null,
    val durationSec: Int? = null,
)
