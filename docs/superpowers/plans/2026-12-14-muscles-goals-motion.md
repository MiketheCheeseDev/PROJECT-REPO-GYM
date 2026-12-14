# Muscles, goals, ranks and motion Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Finer muscles with a detailed tappable body figure, reworked exercise screens, goals and strength ranks, and motion across the app.

**Architecture:** Data first (enum change + Room migration 2 to 3 + backup mapping), then one reusable `BodyFigure` composable used by statistics and exercises, then goals and ranks as pure domain functions with thin repositories and screens, then motion as a pass over existing screens.

**Tech Stack:** Kotlin 2.3, Jetpack Compose (BOM 2025.12.01, Material 3), Room 2.8.4, DataStore, kotlinx.serialization, Robolectric 4.16 tests.

**Spec:** `docs/superpowers/specs/2026-12-14-muscles-goals-motion-design.md`

## Global Constraints

- Room database version 3, written migration from 2; schemas exported to `app/schemas`.
- Old muscle names map as: BACK to LATS, SHOULDERS to FRONT_DELTS, CORE to ABS.
- Backups from 0.1.0 (JSON) and 0.2.0 (zip) must restore.
- Every transition under 300 ms; nothing blocks input.
- No new libraries. No colour literals in screens. Dimens on the 4 dp base.
- Rank thresholds exactly as in the spec table.
- Version for the release build: name `0.3.0-beta`, code 8.

## Review Focus

1. A 0.2.0 database with custom exercises tagged BACK, SHOULDERS or CORE (main and secondary) opens without a crash and shows LATS, FRONT_DELTS, ABS. Test in Task 1.
2. A 0.1.0 JSON or 0.2.0 zip backup with old names restores. Test in Task 1.
3. Ranks with body weight logged in lb, with no body weight, or with "body weight" in other letter case. Test in Task 5.
4. A measurement goal whose start already equals or passes the target shows 100 %, never divides by zero. Test in Task 4.
5. Deleting an exercise or measurement type that a goal uses removes the goal instead of leaving a broken row. Test in Task 4.

---

### Task 1: Finer muscles in the data

**Files:**
- Modify: `app/src/main/java/com/ironlog/app/data/model/Enums.kt` (MuscleGroup, new MuscleArea)
- Modify: `app/src/main/java/com/ironlog/app/data/db/Entities.kt` (Converters), `IronlogDatabase.kt` (version 3, MIGRATION_2_3), `Daos.kt`
- Modify: `app/src/main/java/com/ironlog/app/data/SeedExercises.kt` (re-tag all), `data/repo/ExerciseRepository.kt` (seed version 3), `data/settings/SettingsRepository.kt` (nothing new beyond seed version)
- Modify: every `MuscleGroup.X` use that no longer exists (ExerciseEditor `NotSecondary`, BodyMap until Task 2 replaces it, tests)
- Test: `app/src/test/java/com/ironlog/app/data/MigrationTest.kt`, `data/BodyAndBackupTest.kt`

**Interfaces:**
- Produces: `enum class MuscleArea(val label: String) { CHEST, BACK, SHOULDERS, ARMS, CORE, LEGS, FULL_BODY, CARDIO, OTHER }`; `enum class MuscleGroup(val label: String, val area: MuscleArea)` with the 21 values of the spec; `fun muscleFromName(name: String): MuscleGroup?` (handles legacy names); `IronlogDatabase.MIGRATION_2_3`; `ExerciseRepository.applySeedUpdates(settings)` now also runs version 3 (`retagBuiltIns()`); `ExerciseDao.updateMuscles(name: String, muscle: MuscleGroup, secondary: List<MuscleGroup>)` for built-ins only.

- [ ] **Step 1: Write failing tests**
  - `MigrationTest.migrates2to3MapsOldMuscleNames`: create v2 DB with a custom exercise `muscle='BACK', secondaryMuscles='SHOULDERS,CORE'` and a built-in `Bench Press (Barbell)`; run `MIGRATION_2_3`; open with Room; assert custom has `LATS` and `[FRONT_DELTS, ABS]`.
  - `MigrationTest.seedVersion3RetagsBuiltInsOnly`: after `applySeedUpdates`, `Lat Pulldown (Cable)` main is `LATS`, `Shrug (Barbell)` main is `TRAPS`, custom exercise unchanged.
  - `BodyAndBackupTest.legacyMuscleNamesRestore`: a v1 JSON backup string with `"muscle":"BACK"` and `"secondaryMuscles":["CORE"]` restores to `LATS` / `[ABS]`.
- [ ] **Step 2: Run, expect compile failure or FAIL.** `./gradlew -q testDebugUnitTest --tests '*MigrationTest*' --tests '*BodyAndBackupTest*'`
- [ ] **Step 3: Implement.** Room TypeConverter `MuscleGroup <-> String` via `muscleFromName` (unknown → OTHER) so old rows never crash; `@Serializable(with = MuscleGroupSerializer::class)` on the enum, same mapping; `MIGRATION_2_3` runs `UPDATE exercise SET muscle = ...` for the three names and `REPLACE` on `secondaryMuscles` (safe: no v2 name contains another); seed version 3 overwrites built-ins by name. Re-tag `SeedExercises` with the new muscles: Deadlift main LOWER_BACK with GLUTES, HAMSTRINGS, TRAPS, FOREARMS, QUADS; rows UPPER_BACK with LATS, REAR_DELTS, BICEPS; pulldowns and pull-ups LATS with BICEPS, UPPER_BACK; shrugs TRAPS; OHP FRONT_DELTS with SIDE_DELTS, TRICEPS; lateral raises SIDE_DELTS; rear delt and face pull REAR_DELTS with UPPER_BACK; crunch ABS; side plank and Russian twist OBLIQUES; adduction ADDUCTORS; abduction GLUTES).
- [ ] **Step 4: Run all unit tests, expect PASS.**
- [ ] **Step 5: Commit** "Finer muscle groups with migration and backup mapping".

### Task 2: Detailed body figure and statistics

**Files:**
- Create: `app/src/main/java/com/ironlog/app/ui/body/BodyFigure.kt` (replaces `ui/stats/BodyMap.kt`, which is deleted)
- Modify: `ui/stats/Statistics.kt`, `domain/Insights.kt`
- Test: `app/src/test/java/com/ironlog/app/ui/BodyFigureTest.kt`, `domain/InsightsTest.kt`

**Interfaces:**
- Produces: `enum class FigureView { FRONT, BACK }`; `fun muscleAt(view: FigureView, x: Float, y: Float): MuscleGroup?` (grid coordinates); `val FigureMuscles: Set<MuscleGroup>`; `fun preferredView(muscle: MuscleGroup): FigureView`; `@Composable fun BodyFigure(intensity: Map<MuscleGroup, Float>, modifier: Modifier = Modifier, views: List<FigureView> = FigureView.entries, selected: MuscleGroup? = null, onSelect: ((MuscleGroup?) -> Unit)? = null, showLabels: Boolean = true)`; `fun muscleExercises(workouts: List<WorkoutWithExercises>): Map<MuscleGroup, List<Pair<ExerciseEntity, Double>>>` in Insights (sets per exercise per muscle, primary 1, secondary 0.5, sorted descending).
- Consumes: `MuscleGroup` from Task 1.

- [ ] **Step 1: Write failing tests**
  - `BodyFigureTest.everyBodyMuscleHasARegion`: every MuscleGroup except FULL_BODY, CARDIO, OTHER is in `FigureMuscles`.
  - `BodyFigureTest.hitTestFindsMuscles`: `muscleAt(FRONT, 42f, 47f) == CHEST`, `muscleAt(BACK, 40f, 60f) == LATS`, `muscleAt(FRONT, 50f, 12f) == null` (head).
  - `InsightsTest.muscleExercisesCountsHalfForSecondary`: bench 3 sets gives TRICEPS → [(Bench, 1.5)].
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement.** Grid 100 × 220 per view, smooth paths through edge midpoints as before, paths cached with `drawWithCache`; hit test is point-in-polygon on the raw grid points (mirrored for both sides); tap converts pixel to grid. Colours animate with `animateColorAsState` per muscle. Statistics: tap selects, a card below the figure shows the muscle name, sets, and its exercises (`muscleExercises`), tap again or on empty space clears.
- [ ] **Step 4: Run tests, expect PASS; compile.**
- [ ] **Step 5: Commit** "Detailed body figure, tappable in statistics".

### Task 3: Exercise screens rework

**Files:**
- Modify: `ui/exercises/ExerciseList.kt`, `ExerciseDetail.kt`, `ExerciseEditor.kt`, `data/db/Daos.kt`, `data/repo/ExerciseRepository.kt`
- Test: `app/src/test/java/com/ironlog/app/ui/ExerciseFilterTest.kt`, `data/WorkoutFlowTest.kt` (usage query)

**Interfaces:**
- Produces: `data class ExerciseUsage(...)` already exists in domain for stats; new DAO row `data class ExerciseUse(val exerciseId: Long, val lastUsed: Long, val sessions: Int)` with `ExerciseDao.observeUsage(): Flow<List<ExerciseUse>>` (finished workouts only); `enum class ExerciseSort(val label: String) { NAME("Name"), RECENT("Recently used"), MOST("Most used") }`; `fun filterExercises(all: List<ExerciseEntity>, query: String, area: MuscleArea?, equipment: Equipment?, sort: ExerciseSort, usage: Map<Long, ExerciseUse>): List<ExerciseEntity>`; `fun formatAgo(millis: Long, now: Long): String` ("Today", "Yesterday", "3 days ago", "2 weeks ago", "4 months ago").
- Consumes: `BodyFigure`, `preferredView` from Task 2.

- [ ] **Step 1: Write failing tests**
  - `ExerciseFilterTest.areaMatchesAllItsMuscles`: area BACK returns exercises with LATS, TRAPS, UPPER_BACK, LOWER_BACK main.
  - `ExerciseFilterTest.sortRecentPutsUnusedLast`, `sortMostUsedByCount`, `equipmentFilter`.
  - `ExerciseFilterTest.formatAgo`: 0 days "Today", 1 "Yesterday", 3 "3 days ago", 15 "2 weeks ago", 120 "4 months ago".
  - `WorkoutFlowTest.usageCountsFinishedWorkoutsOnly`.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement.** List: search field, chips Area / Equipment / Sort with dropdown menus; rows with a 40 × 56 dp single-view `BodyFigure` thumbnail (`showLabels = false`), "Main · Equipment", trailing `formatAgo` when used. Picker shares it. Detail: Muscles card (both views, Main and Also works chips). Editor: main and secondary chips grouped under area headings, live figure preview.
- [ ] **Step 4: Run tests, expect PASS.**
- [ ] **Step 5: Commit** "Exercise list, detail and editor show muscles".

### Task 4: Goals

**Files:**
- Create: `domain/Goals.kt`, `data/repo/GoalRepository.kt`, `ui/goals/Goals.kt` (list + card), `ui/goals/GoalEditor.kt`
- Modify: `data/db/Entities.kt` (GoalEntity, GoalKind), `IronlogDatabase.kt` (goal table in v3 and MIGRATION_2_3), `Daos.kt` (GoalDao), `IronlogApp.kt` (container), `data/backup/BackupManager.kt` (goals in backup, optional field), `ui/profile/Profile.kt`, `ui/workout/WorkoutHome`, `ui/history` summary, `ui/IronlogNavHost.kt`, `ui/workout/ActiveWorkout.kt` (check after finish), `ui/body/Measurements.kt` (check after log)
- Test: `domain/GoalsTest.kt`, `data/GoalRepositoryTest.kt`

**Interfaces:**
- Produces: `enum class GoalKind { WEEKLY_WORKOUTS, LIFT, MEASUREMENT }`; `GoalEntity(id, kind, exerciseId: Long?, recordKind: RecordKind?, measurementTypeId: Long?, target: Double, startValue: Double, deadline: Long?, createdAt: Long, achievedAt: Long?)` with FKs CASCADE to exercise and measurement_type; `data class GoalProgress(val goal: GoalEntity, val current: Double?, val fraction: Float, val reached: Boolean, val daysLeft: Long?, val missed: Boolean)`; `fun progressFraction(start: Double, current: Double?, target: Double): Float` (direction from start to target, clamped 0..1, start == target gives 1 when current reaches target); `fun weeklyCount(points: List<Long>, today: LocalDate, zone: ZoneId): Int`; `fun weeklyStreak(points: List<Long>, target: Int, today: LocalDate, zone: ZoneId): Int` (current week counts once met, never breaks the streak while in progress); `GoalRepository.observeProgress(): Flow<List<GoalProgress>>`, `checkAchievements(now: Long): List<GoalEntity>` (sets achievedAt once, returns newly reached).
- Consumes: records (`computeRecords`, `valueOf`), measurements.

- [ ] **Step 1: Write failing tests**
  - `GoalsTest.progressGainAndLose`: (80, 90, 100) = 0.5; (90, 85, 80) = 0.5; (90, 95, 80) = 0; (100, 100, 100) = 1.
  - `GoalsTest.startAlreadyPastTarget`: (79, 79, 80 lose) = 1 and no NaN.
  - `GoalsTest.weeklyStreak`: target 2; last three full weeks 2, 3, 1 → 2; current week 0 does not break it.
  - `GoalRepositoryTest.liftGoalReachedOnce`: insert goal Bench HEAVIEST 100; finish workout with 100 × 1; `checkAchievements` returns it, second call returns empty.
  - `GoalRepositoryTest.deletingExerciseDeletesGoal`.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement** domain, DAO, repository; screens: Profile Goals card (up to three, "All goals"), Goals screen (active then reached, FAB add, tap to edit), GoalEditor (type segmented: Workouts per week, Lift, Body; fields per type; deadline via `DatePickerDialogFor(millis, onPick, onDismiss, future = true)`, a new parameter that allows today and later instead of today and earlier), workout home weekly line, workout summary "Goals reached" card.
- [ ] **Step 4: Run tests, expect PASS.**
- [ ] **Step 5: Commit** "Goals: weekly target, lift and body goals".

### Task 5: Strength ranks

**Files:**
- Create: `domain/Ranks.kt`, `ui/goals/Ranks.kt`
- Modify: `data/settings/SettingsRepository.kt` (`rankStandard: RankStandard?`, key `rank_standard`), `ui/profile/Profile.kt`, nav host
- Test: `domain/RanksTest.kt`

**Interfaces:**
- Produces: `enum class RankStandard(val label: String) { MEN("Men"), WOMEN("Women") }`; `enum class RankLevel(val label: String) { BEGINNER, NOVICE, INTERMEDIATE, ADVANCED, ELITE }`; `enum class RankLift(val exerciseName: String, val label: String)` for the four barbell lifts; `fun thresholds(lift: RankLift, standard: RankStandard): List<Double>` (four ratios from the spec table); `data class LiftRank(val lift: RankLift, val oneRepMaxKg: Double?, val level: RankLevel?, val nextLevel: RankLevel?, val kgToNext: Double?)`; `fun rankLift(lift, oneRepMaxKg: Double?, bodyWeightKg: Double, standard): LiftRank`; `fun latestBodyWeightKg(types: List<MeasurementTypeEntity>, values: List<MeasurementEntity>): Double?` (name "body weight" any case, unit kg or lb).
- [ ] **Step 1: Write failing tests**
  - `RanksTest.levelsAtBoundaries`: men bench, 80 kg body weight: 59.9 kg → BEGINNER, 60 → NOVICE, 120 → ADVANCED, 160 → ELITE with no next.
  - `RanksTest.kgToNext`: men squat 80 kg, 100 kg 1RM → NOVICE, 20 kg to INTERMEDIATE.
  - `RanksTest.bodyWeightInPounds`: type "Body Weight" unit "lb" value 176.37 → 80.0 kg (±0.01).
  - `RanksTest.noBodyWeight`: no matching type → null.
- [ ] **Step 2: Run, expect FAIL.**
- [ ] **Step 3: Implement**; Profile Ranks card (asks standard once with two buttons, asks for body weight if missing), Ranks screen with ladder per lift.
- [ ] **Step 4: Run tests, expect PASS.**
- [ ] **Step 5: Commit** "Strength ranks for the main lifts".

### Task 6: Motion

**Files:**
- Modify: `ui/IronlogNavHost.kt`, `ui/workout/ActiveWorkout.kt`, `ui/components/Charts.kt`, `ui/history/History.kt` (summary), `ui/body/BodyScreen.kt`, lists in goals and measurements
- Test: existing suite + screenshot tour

- [ ] **Step 1: Implement** nav transitions (`slideInHorizontally { it / 4 } + fadeIn`, 280 ms, tab to tab cross-fade 200 ms, pop reversed); set row `animateColorAsState` to success tint and check `animateFloatAsState` spring scale; `Modifier.animateItem()` on lazy items listed in the spec; charts draw-in via `Animatable(0f)` once per data set; summary records and goals enter with staggered `AnimatedVisibility` (scale 0.9 + fade, 40 ms stagger); Body FAB `AnimatedContent` with scale.
- [ ] **Step 2: Run all tests, expect PASS** (the tour waits for idle, so finite animations are fine).
- [ ] **Step 3: Commit** "Motion: transitions, set ticks, lists, charts, summary".

### Task 7: Verify and ship

- [ ] Extend `ScreenshotTour`: exercises list with thumbnails and filters, exercise detail muscles card, editor, statistics with a selected muscle, goals card and screen, goal editor, ranks; review every shot.
- [ ] Run `./gradlew -q testDebugUnitTest` (all pass) and the tour with `-Pscreenshots`.
- [ ] Update README feature text and the spec's "Left to the builder" decisions if any changed.
- [ ] Build signed release `0.3.0-beta` code 8, verify with apksigner (same certificate), push, watch CI, send the APK.
