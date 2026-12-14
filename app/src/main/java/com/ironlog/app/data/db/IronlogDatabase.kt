package com.ironlog.app.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        ExerciseEntity::class,
        RoutineEntity::class,
        RoutineExerciseEntity::class,
        RoutineSetEntity::class,
        WorkoutEntity::class,
        WorkoutExerciseEntity::class,
        WorkoutSetEntity::class,
        MeasurementTypeEntity::class,
        MeasurementEntity::class,
        ProgressPhotoEntity::class,
    ],
    // Version 2 adds measurements, progress photos and secondary muscles. Every schema is exported
    // to app/schemas; a new version needs a migration (see MigrationTest), never a wipe.
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@TypeConverters(Converters::class)
abstract class IronlogDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun routineDao(): RoutineDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun backupDao(): BackupDao
    abstract fun bodyDao(): BodyDao

    companion object {
        const val NAME = "ironlog.db"

        fun create(context: Context): IronlogDatabase =
            Room.databaseBuilder(context, IronlogDatabase::class.java, NAME).build()

        fun inMemory(context: Context): IronlogDatabase =
            Room.inMemoryDatabaseBuilder(context, IronlogDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
