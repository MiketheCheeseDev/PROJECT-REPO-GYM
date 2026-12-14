package com.ironlog.app.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
        GoalEntity::class,
    ],
    // Version 2 adds measurements, progress photos and secondary muscles. Version 3 splits back,
    // shoulders and core into finer muscles and adds goals. Every schema is exported to app/schemas; a new version
    // needs a migration (see MigrationTest), never a wipe.
    version = 3,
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
    abstract fun goalDao(): GoalDao

    companion object {
        const val NAME = "ironlog.db"

        /**
         * Back, shoulders and core became finer muscles; old values get their closest new one.
         * Goals get their table.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // No old muscle name is part of another, so plain text replacement is safe.
                listOf("BACK" to "LATS", "SHOULDERS" to "FRONT_DELTS", "CORE" to "ABS").forEach { (old, new) ->
                    db.execSQL("UPDATE exercise SET muscle = ? WHERE muscle = ?", arrayOf(new, old))
                    db.execSQL("UPDATE exercise SET secondaryMuscles = REPLACE(secondaryMuscles, ?, ?)", arrayOf(old, new))
                }
                // Same statements as in schemas/3.json.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `goal` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`exerciseId` INTEGER, `recordKind` TEXT, `measurementTypeId` INTEGER, `target` REAL NOT NULL, " +
                        "`startValue` REAL NOT NULL, `deadline` INTEGER, `createdAt` INTEGER NOT NULL, `achievedAt` INTEGER, " +
                        "`archived` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`exerciseId`) REFERENCES `exercise`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`measurementTypeId`) REFERENCES `measurement_type`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_exerciseId` ON `goal` (`exerciseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_goal_measurementTypeId` ON `goal` (`measurementTypeId`)")
            }
        }

        fun create(context: Context, name: String = NAME): IronlogDatabase =
            Room.databaseBuilder(context, IronlogDatabase::class.java, name)
                .addMigrations(MIGRATION_2_3)
                .build()

        fun inMemory(context: Context): IronlogDatabase =
            Room.inMemoryDatabaseBuilder(context, IronlogDatabase::class.java)
                .allowMainThreadQueries()
                .build()
    }
}
