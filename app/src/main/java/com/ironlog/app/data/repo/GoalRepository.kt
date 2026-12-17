package com.ironlog.app.data.repo

import androidx.room.withTransaction
import com.ironlog.app.data.db.ExerciseEntity
import com.ironlog.app.data.db.GoalEntity
import com.ironlog.app.data.db.IronlogDatabase
import com.ironlog.app.data.db.MeasurementEntity
import com.ironlog.app.data.db.MeasurementTypeEntity
import com.ironlog.app.data.db.WorkoutWithExercises
import com.ironlog.app.data.model.GoalKind
import com.ironlog.app.domain.GoalProgress
import com.ironlog.app.domain.computeRecords
import com.ironlog.app.domain.goalProgress
import com.ironlog.app.domain.valueOf
import com.ironlog.app.domain.weeklyCount
import com.ironlog.app.domain.weeklyStreak
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Everything a goal's progress is worked out from. */
private class GoalData(
    val workouts: List<WorkoutWithExercises>,
    val exercises: Map<Long, ExerciseEntity>,
    val types: Map<Long, MeasurementTypeEntity>,
    val measurements: List<MeasurementEntity>,
)

class GoalRepository(
    private val db: IronlogDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    private val dao = db.goalDao()
    private val body = db.bodyDao()

    private fun data(): Flow<GoalData> = combine(
        db.workoutDao().observeFinished(),
        db.exerciseDao().observeAll(),
        body.observeTypes(),
        body.observeMeasurements(),
    ) { workouts, exercises, types, measurements ->
        GoalData(workouts, exercises.associateBy { it.id }, types.associateBy { it.id }, measurements)
    }

    /** Active goals first, oldest first, then reached ones, newest first. */
    /** The weekly workout goal's target, when one is set. */
    fun observeWeeklyTarget(): Flow<Int?> =
        dao.observeAll().map { goals -> goals.firstOrNull { it.kind == GoalKind.WEEKLY_WORKOUTS }?.target?.toInt() }

    fun observeProgress(): Flow<List<GoalProgress>> = combine(dao.observeAll(), data()) { goals, d ->
        val today = LocalDate.ofInstant(Instant.ofEpochMilli(clock()), zone)
        val all = goals.map { progressOf(it, d, today) }
        all.filter { !it.reached || it.goal.kind == GoalKind.WEEKLY_WORKOUTS } +
            all.filter { it.reached && it.goal.kind != GoalKind.WEEKLY_WORKOUTS }.sortedByDescending { it.goal.achievedAt ?: 0 }
    }

    private fun progressOf(goal: GoalEntity, d: GoalData, today: LocalDate): GoalProgress = when (goal.kind) {
        GoalKind.WEEKLY_WORKOUTS -> {
            val starts = d.workouts.map { it.workout.startedAt }
            goalProgress(
                goal, weeklyCount(starts, today, zone).toDouble(), today, zone,
                streak = weeklyStreak(starts, goal.target.toInt(), today, zone),
            )
        }
        GoalKind.LIFT -> goalProgress(goal, liftBest(goal, d.workouts), today, zone, subject = d.exercises[goal.exerciseId]?.name.orEmpty())
        GoalKind.MEASUREMENT -> {
            val type = d.types[goal.measurementTypeId]
            goalProgress(goal, latest(goal, d.measurements), today, zone, subject = type?.name.orEmpty(), unit = type?.unit.orEmpty())
        }
    }

    private fun liftBest(goal: GoalEntity, workouts: List<WorkoutWithExercises>): Double? {
        val kind = goal.recordKind ?: return null
        val sets = workouts.flatMap { w -> w.exercises.filter { it.exercise.id == goal.exerciseId }.flatMap { it.sets } }
        return computeRecords(sets).valueOf(kind)
    }

    private fun latest(goal: GoalEntity, measurements: List<MeasurementEntity>): Double? =
        measurements.filter { it.typeId == goal.measurementTypeId }.maxWithOrNull(compareBy({ it.takenAt }, { it.id }))?.value

    /** The value a new goal of this kind would start from: best lift or latest measurement now. */
    suspend fun currentValue(goal: GoalEntity): Double? {
        val d = data().first()
        return when (goal.kind) {
            GoalKind.WEEKLY_WORKOUTS -> null
            GoalKind.LIFT -> liftBest(goal, d.workouts)
            GoalKind.MEASUREMENT -> latest(goal, d.measurements)
        }
    }

    suspend fun get(id: Long): GoalEntity? = dao.get(id)

    /** Inserts or updates. A new weekly goal replaces the one before it. */
    suspend fun save(goal: GoalEntity): Long = db.withTransaction {
        if (goal.id == 0L) {
            if (goal.kind == GoalKind.WEEKLY_WORKOUTS) dao.archiveWeekly()
            dao.insert(goal)
        } else {
            dao.update(goal)
            goal.id
        }
    }

    suspend fun delete(goal: GoalEntity) = dao.delete(goal)

    /**
     * Marks lift and body goals that are reached now and were not before; returns them. Called after
     * a workout is finished and after measurements are logged. Weekly goals are never "done".
     */
    suspend fun checkAchievements(now: Long = clock()): List<GoalEntity> {
        val d = data().first()
        val today = LocalDate.ofInstant(Instant.ofEpochMilli(now), zone)
        val newlyReached = dao.all()
            .filter { it.kind != GoalKind.WEEKLY_WORKOUTS && it.achievedAt == null }
            .filter { progressOf(it, d, today).reached }
        newlyReached.forEach { dao.markAchieved(it.id, now) }
        return newlyReached.map { it.copy(achievedAt = now) }
    }

    /** Lift and body goals reached between [from] and [to], for the workout summary. */
    suspend fun reachedBetween(from: Long, to: Long): List<GoalProgress> =
        observeProgress().first().filter { p -> p.goal.achievedAt?.let { it in from..to } == true }
}
