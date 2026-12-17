# Supersets Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Group adjacent exercises into supersets in routines and workouts, show them, rest only after the last exercise of a group, and ship 0.6.0-beta (code 11).

**Architecture:** One nullable `supersetId: Int?` per routine/workout exercise. All grouping rules are pure functions over the ordered list of ids (`domain/Supersets.kt`); repositories and the routine editor apply them after every change to the order or membership, so stored ids are always normalized (1..n in order, runs of 2 or more only).

**Tech Stack:** Kotlin, Room 2.8.4 (DB v5), Compose Material 3, Robolectric 4.16.

**Spec:** `docs/superpowers/specs/2026-12-17-ironlog-1-0-design.md`, section "1. Supersets" (plus Constraints).

## Global Constraints

- DB version 5 with `MIGRATION_4_5`; migration test; `app/schemas/.../5.json` committed.
- Old backups must restore: the new field defaults to `null`.
- 0.4 design rules: no colour literals, typography roles only, `Dimens` for spacing, named constants for odd values.
- Copy: "Superset with next", "Remove from superset", labels "Superset A", "Superset B", ...
- No new dependencies. Release 0.6.0-beta, version code 11.
- Tests: `./gradlew -q testDebugUnitTest` from the repo root, Robolectric `@Config(sdk = [34])`.

## Review Focus

1. Finishing a workout deletes exercises with no done sets; a superset partner left alone must lose its label (normalize inside `finish`). Test in Task 3.
2. A 0.5 backup (no `supersetId` keys) restores with every exercise ungrouped. Test in Task 2.
3. Moving an exercise away from its partner dissolves a pair, and moving a non-member into a group's middle splits it into two groups with different letters. Tests in Task 1 and Task 3.
4. Ticking a set of the first exercise of a superset must not start the rest timer; the last exercise's set must; exercises outside supersets behave as before. Test in Task 1 (rule) and Task 3 (wiring is one call).
5. Replacing an exercise keeps it in its superset; duplicating a routine and saving a workout as a routine keep the groups. Tests in Task 2.

---

### Task 1: Superset rules

**Files:**
- Create: `app/src/main/java/com/ironlog/app/domain/Supersets.kt`
- Test: `app/src/test/java/com/ironlog/app/domain/SupersetsTest.kt`

**Interfaces:**
- Produces (all take the ids in display order, `null` = not grouped):
  - `fun normalizeSupersets(ids: List<Int?>): List<Int?>` — each maximal run of equal non-null ids of length ≥ 2 keeps a group; runs get 1, 2, 3 ... in order of appearance; everything else `null`.
  - `fun linkWithNext(ids: List<Int?>, index: Int): List<Int?>` — puts `index` and `index + 1` (and the rest of both their groups) into one group; normalized result. No-op (normalized input) when `index + 1` is out of range.
  - `fun unlinkSuperset(ids: List<Int?>, index: Int): List<Int?>` — sets `index` to null; normalized result (a pair dissolves; a run split by the removal becomes two groups only if each side still has ≥ 2).
  - `fun canLinkWithNext(ids: List<Int?>, index: Int): Boolean` — a next exercise exists and is not in the same group.
  - `fun supersetLabels(ids: List<Int?>): List<String?>` — "Superset A", "Superset B" by order of appearance of the normalized groups; letters A–Z, then "Superset 27" etc.
  - `fun restsAfter(ids: List<Int?>, index: Int): Boolean` — true when `index` is not in a group or is the last of its run.

- [ ] **Step 1: Write the failing tests** in `SupersetsTest` (plain JUnit):
  - `normalizeKeepsRunsOfTwoAndRenumbers`: `normalizeSupersets(listOf(7, 7, null, 3, 3, 3))` == `listOf(1, 1, null, 2, 2, 2)`
  - `normalizeDropsLoneMembers`: `listOf(1, null, 1)` → `listOf(null, null, null)`
  - `normalizeSplitsSeparatedRuns`: `listOf(1, 1, null, 1, 1)` → `listOf(1, 1, null, 2, 2)`
  - `linkJoinsTwoUngrouped`: `linkWithNext(listOf(null, null, null), 1)` == `listOf(null, 1, 1)`
  - `linkAddsToExistingGroup`: `linkWithNext(listOf(1, 1, null), 1)` == `listOf(1, 1, 1)`
  - `linkMergesTwoGroups`: `linkWithNext(listOf(1, 1, 2, 2), 1)` == `listOf(1, 1, 1, 1)`
  - `linkAtEndDoesNothing`: `linkWithNext(listOf(null, null), 1)` == `listOf(null, null)`
  - `unlinkDissolvesPair`: `unlinkSuperset(listOf(1, 1), 0)` == `listOf(null, null)`
  - `unlinkMiddleOfFourSplits`: `unlinkSuperset(listOf(1, 1, 1, 1, 1), 2)` == `listOf(1, 1, null, 2, 2)`
  - `canLink`: false at the last index, false when next is in the same group, true for `listOf(1, 1, null)` at 1
  - `labelsByLetter`: `supersetLabels(listOf(null, 1, 1, 2, 2))` == `listOf(null, "Superset A", "Superset A", "Superset B", "Superset B")`
  - `restOnlyAfterLastOfGroup`: for `listOf(1, 1, null)`: index 0 false, 1 true, 2 true
  - `movedAwayPairDissolves` (Review Focus 3): `normalizeSupersets(listOf(1, null, 1))` all null (what a move produces)

- [ ] **Step 2: Run to see them fail**
  Run: `./gradlew -q testDebugUnitTest --tests '*SupersetsTest*'`
  Expected: compilation failure, unresolved `normalizeSupersets`.

- [ ] **Step 3: Implement the six functions** in `domain/Supersets.kt`. `linkWithNext`: take the target id = `ids[index] ?: ids[index+1] ?: (max id + 1)`, rewrite every member of both groups (and the two positions) to it, then normalize.

- [ ] **Step 4: Run to see them pass** — same command, Expected: BUILD SUCCESSFUL, 0 failures.

- [ ] **Step 5: Commit** `git commit -m "Supersets: grouping rules"`

### Task 2: Storage, migration and copies

**Files:**
- Modify: `data/db/Entities.kt` (`RoutineExerciseEntity`, `WorkoutExerciseEntity`: `val supersetId: Int? = null` as the last field)
- Modify: `data/model/Drafts.kt` (`DraftExercise`: `val supersetId: Int? = null`)
- Modify: `data/db/IronlogDatabase.kt` (version 5, `MIGRATION_4_5`: `ALTER TABLE routine_exercise ADD COLUMN supersetId INTEGER` and the same for `workout_exercise`; register it)
- Modify: `data/repo/RoutineRepository.kt` (`loadDraft`, `save`, `createFromWorkout` carry the id; `save` stores `normalizeSupersets` of the draft's ids)
- Modify: `data/repo/WorkoutRepository.kt` (`startFromRoutine` copies the id)
- Create: `app/schemas/com.ironlog.app.data.db.IronlogDatabase/5.json` (generated by the build)
- Test: `data/MigrationTest.kt`, `data/WorkoutFlowTest.kt`, `data/BodyAndBackupTest.kt`

**Interfaces:**
- Consumes: `normalizeSupersets` (Task 1).
- Produces: `supersetId` on `RoutineExerciseEntity`, `WorkoutExerciseEntity`, `DraftExercise`; `IronlogDatabase.MIGRATION_4_5`.

- [ ] **Step 1: Write the failing tests**
  - `MigrationTest.version4DataSurvivesAndSupersetColumnsExist`: create v4, insert one routine_exercise and one workout_exercise row, `runMigrationsAndValidate(dbName, 5, true, MIGRATION_4_5)`, the rows are still there and `supersetId` reads NULL.
  - `WorkoutFlowTest.supersetsCarryFromRoutineToWorkoutAndBack`: save a draft with three exercises `supersetId = 1, 1, null`; `startFromRoutine` gives workout exercises with `1, 1, null`; `createFromWorkout` gives a routine whose `loadDraft` has `1, 1, null`; `duplicate` keeps `1, 1, null` (Review Focus 5).
  - `WorkoutFlowTest.savingADraftNormalizesGroups`: a draft with `5, null, 5` saves as `null, null, null`.
  - `BodyAndBackupTest.backupWithoutSupersetsStillRestores` (Review Focus 2): a JSON backup whose exercise objects have no `supersetId` key restores; every `supersetId` is null.
- [ ] **Step 2: Run to see them fail** — `./gradlew -q testDebugUnitTest --tests '*MigrationTest*' --tests '*WorkoutFlowTest*' --tests '*BodyAndBackupTest*'`. Expected: compile errors on `supersetId` / `MIGRATION_4_5`.
- [ ] **Step 3: Implement** the fields, migration and the copies listed above.
- [ ] **Step 4: Run to see them pass** — same command; Expected: 0 failures, and `5.json` exists.
- [ ] **Step 5: Commit** `git commit -m "Supersets: store groups (DB v5) and keep them when copying"`

### Task 3: Linking, keeping groups valid, rest rule

**Files:**
- Modify: `data/repo/WorkoutRepository.kt`
- Modify: `ui/routine/RoutineEditor.kt` (`RoutineEditorViewModel`)
- Modify: `ui/workout/ActiveWorkout.kt` (`ActiveWorkoutViewModel`)
- Test: `data/WorkoutFlowTest.kt`

**Interfaces:**
- Consumes: Task 1 functions; Task 2 fields.
- Produces:
  - `WorkoutRepository.linkSupersetWithNext(workoutId: Long, workoutExerciseId: Long)`
  - `WorkoutRepository.unlinkSuperset(workoutId: Long, workoutExerciseId: Long)`
  - private `WorkoutRepository.normalizeSupersets(workoutId: Long)` (inside the caller's transaction), called at the end of `moveExercise`, `removeExercise` (now takes the workout id: `removeExercise(workoutId: Long, workoutExerciseId: Long)`), and `finish`.
  - `RoutineEditorViewModel.linkWithNext(exKey: Long)`, `unlinkSuperset(exKey: Long)`; `move` and `remove` normalize.
  - `ActiveWorkoutViewModel.linkWithNext(id: Long)`, `unlinkSuperset(id: Long)`; `toggleDone` starts rest only when `restsAfter(ids, index)`.

- [ ] **Step 1: Write the failing tests** in `WorkoutFlowTest`:
  - `linkAndUnlinkInAWorkout`: three exercises; link first with next → `1, 1, null`; link second with next → `1, 1, 1`; unlink the middle → `null, null, null` (one left on each side)
  - `movingAwayFromAPartnerDissolvesThePair` (Review Focus 3): `1, 1, null`, move the second down → `null, null, null`
  - `removingAPartnerDissolvesThePair`: `1, 1`, remove the first → remaining `null`
  - `finishDropsLonePartner` (Review Focus 1): bench and squat linked, only bench has a done set; `finish` → the bench exercise's `supersetId` is null
- [ ] **Step 2: Run to see them fail** — `./gradlew -q testDebugUnitTest --tests '*WorkoutFlowTest*'`. Expected: unresolved `linkSupersetWithNext`.
- [ ] **Step 3: Implement** the repository functions; update callers of `removeExercise`; add the VM functions; change `toggleDone` to look up the exercise's index in `workout.value?.orderedExercises` and start rest only if `restsAfter(...)` (missing workout → rest as before). Rest seconds stay the ticked exercise's own.
- [ ] **Step 4: Run to see them pass** — same command; 0 failures.
- [ ] **Step 5: Commit** `git commit -m "Supersets: link, unlink, keep groups valid, rest after the last exercise"`

### Task 4: Showing supersets

**UI checklist (from the existing routine editor and active workout cards; finding-patterns kept compact):**
- Cards stay `Card(colors = surfaceContainer)`; the superset adds a bar of `Dimens.xs` along the left edge in `colorScheme.primary`, drawn inside the card's clip.
- The label "Superset A" sits above the exercise name in the card header, `labelMedium`, `colorScheme.primary`. Same label in the history workout detail above the exercise name.
- Menu items go into the existing MoreVert menus, after "Move down": "Superset with next" (only when `canLinkWithNext`) and "Remove from superset" (only when grouped).
- No literals: shared pieces `Modifier.supersetBar(show: Boolean)` and `SupersetLabel(text: String)` in `ui/components/Common.kt`.

**Files:**
- Modify: `ui/components/Common.kt`, `ui/routine/RoutineEditor.kt`, `ui/workout/ActiveWorkout.kt`, `ui/history/History.kt`
- Modify: `data/backup/CsvExport.kt` (last column `superset`, the letter only: `A`, `B`, empty when not grouped)
- Test: `data/BodyAndBackupTest.kt` (`csvHasOneRowPerCompletedSetInTheChosenUnit` header + a grouped row ends with `,A`), `ScreenshotTour.kt` (new shots)

- [ ] **Step 1: Write the failing test** — extend the CSV test: header ends `,notes,superset`; with the workout's exercise in a superset the row ends `,A`.
- [ ] **Step 2: Run to see it fail** — `./gradlew -q testDebugUnitTest --tests '*BodyAndBackupTest*'`.
- [ ] **Step 3: Implement** the CSV column, the shared pieces, the menus, labels and bars.
- [ ] **Step 4: Tour**: the tour's seeded routine gets two exercises with `supersetId = 1`, so the existing shots `02-active-workout` and `10-routine-editor` show a superset; add `10b-routine-superset-menu` (the editor's menu open on an ungrouped exercise, showing "Superset with next"). Run the tour command; Expected: the PNGs show the label and the bar.
- [ ] **Step 5: Full suite** `./gradlew -q testDebugUnitTest`; 0 failures.
- [ ] **Step 6: Commit** `git commit -m "Supersets: labels, bars, menus, history and CSV"`

### Task 5: Ship 0.6.0-beta

- [ ] README: one paragraph on supersets in the features list.
- [ ] Full suite green; signed release build with `IRONLOG_VERSION_NAME=0.6.0-beta IRONLOG_VERSION_CODE=11`; `apksigner verify --print-certs` shows the known SHA-256; `aapt2 dump badging` shows `versionCode='11' versionName='0.6.0-beta'`.
- [ ] Copy the APK to the scratchpad as `Ironlog-0.6.0-beta.apk` (never into the repo); commit README; push; CI run for the head SHA succeeds.
