# Coach Builds Routines and 1.0.0 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The coach builds routines on request (structured output limited to the exercise library), shows them as cards that save into the routine list, and four deferred coach fixes land. Ships as 1.0.0 (code 14).

**Architecture:** `GeminiClient.generate` takes an optional JSON schema. A pure `CoachRoutines.kt` holds the schema, the parser with its limits, the plain-text form for history and the routine draft for saving. `CoachRepository` stores the request as a question and the answer with a `routines` JSON column (database version 7). The Coach screen gets a chip, a menu item, a dialog and routine cards.

**Tech Stack:** Gemini REST v1beta `generationConfig.responseMimeType = "application/json"` and `responseJsonSchema`, kotlinx.serialization, Room 2.8.4, Compose M3.

**Spec:** `docs/superpowers/specs/2026-12-17-ironlog-1-0-design.md`, section 4 and "1.0.0 polish".

## Global Constraints

- Schema: `{ message: string, routines: [ { name, notes, exercises: [ { exercise: <enum of every exercise name in the library>, superset: string|null, sets: integer, reps: integer, weightKg: number|null, restSeconds: integer|null } ] } ] }`. Limits are checked when parsing, not in the schema: 1 to 7 routines, 1 to 12 exercises, 1 to 10 sets, 1 to 50 reps.
- Asking: chip "Build me a routine", menu item "Build a routine", dialog "What should it be?" with placeholder "4 days, upper/lower, 60 minutes, dumbbells only" and "Build". Same one-time consent as questions.
- Stored: the request as a question "Build a routine: ..."; the answer's text is `message`; `coach_message.routines` (nullable JSON). Database version 7 (`MIGRATION_6_7`; version 6 went to Health Connect).
- Later questions get earlier routines as plain text after the message.
- Card: name, notes, one line per exercise ("Bench Press (Barbell)  4 × 8  80 kg", superset letters shown), "Save routine"; saving adds the routine at the end of the list (supersets included), the button becomes "Saved", kept across restarts.
- Fixes: a Keystore failure while saving the key shows an error instead of closing the app; a timeout says it took too long instead of "No connection"; chat bubbles tell TalkBack who wrote them; the model picker handles any failure.
- Copy: sentence case, no dashes. Version 1.0.0, code 14. No model identifiers in commits or code beyond the app's existing default model setting.

## Review Focus

1. A routine request that fails (offline, timeout, cut off) keeps the question, and Retry asks for routines again, not a chat answer. Test in Task 2.
2. An answer that is not valid JSON, or valid JSON with nothing usable, gives a readable error and stores no empty answer. Tests in Tasks 1 and 2.
3. A saved routine that is later deleted from Routines shows "Save routine" again on its card. Test in Task 3.
4. An exercise renamed or deleted between the answer and "Save routine": the routine saves with the exercises still found (any letter case); none found saves nothing and says so. Test in Task 2.
5. Duration exercises (Plank) and reps-only exercises (Dips) save sensibly: duration as seconds, reps-only without weight. Tests in Tasks 1 and 2.

---

### Task 1: Structured output, timeout, routine parsing

**Files:**
- Modify: `app/src/main/java/com/ironlog/app/data/coach/GeminiClient.kt`
- Create: `app/src/main/java/com/ironlog/app/domain/CoachRoutines.kt`
- Test: `app/src/test/java/com/ironlog/app/data/coach/GeminiClientTest.kt`, `app/src/test/java/com/ironlog/app/domain/CoachRoutinesTest.kt`

**Interfaces:**
- Produces: `GeminiClient.generate(apiKey, model, system, turns, schema: JsonObject? = null, maxOutputTokens: Int = 8192): CoachReply`; `CoachError.Timeout`; in `CoachRoutines.kt`: `@Serializable data class PlannedExercise(exercise: String, superset: String? = null, sets: Int, reps: Int, weightKg: Double? = null, restSeconds: Int? = null)`, `@Serializable data class PlannedRoutine(name: String, notes: String = "", exercises: List<PlannedExercise>, savedAs: Long? = null)`, `data class CoachRoutines(message: String, routines: List<PlannedRoutine>)`, `fun routineSchema(exerciseNames: List<String>): JsonObject`, `fun parseRoutines(json: String, library: List<ExerciseEntity>): CoachRoutines`, `fun encodeRoutines(routines: List<PlannedRoutine>): String`, `fun decodeRoutines(json: String?): List<PlannedRoutine>`, `fun routineLine(e: PlannedExercise, type: ExerciseType, unit: WeightUnit): String`, `fun routinesText(routines: List<PlannedRoutine>, library: List<ExerciseEntity>, unit: WeightUnit): String`.

- [ ] **Step 1: Failing tests.** GeminiClientTest: `schemaGoesIntoGenerationConfig` (body `generationConfig.responseMimeType == "application/json"`, `responseJsonSchema` equals the given object, `maxOutputTokens` as given), `noSchemaSendsNoMimeType`, `timeoutIsNotOffline` (transport throws `SocketTimeoutException` → `CoachError.Timeout`). CoachRoutinesTest: `schemaListsEveryExerciseName`, `parsesRoutinesAndKeepsLibraryNames` (case-insensitive match returns the library's spelling), `limitsAreApplied` (8 routines → 7, 13 exercises → 12, sets 0 → 1 and 14 → 10, reps 80 → 50), `unknownExercisesAndEmptyRoutinesAreDropped`, `durationTakesSecondsAndRepsOnlyDropsWeight` (Plank reps 45 → 45 s, clamped 5..600; Dips weightKg 20 → null), `notJsonThrowsUnreadable` (`CoachError.Server` with "Unreadable answer"), `roundTripKeepsSavedAs`, `linesReadLikeTheSpec` ("Bench Press (Barbell)  4 × 8  80 kg", "Plank  3 × 45 s", "Dips  3 × 12", lb converts).
- [ ] **Step 2: Run** `./gradlew -q :app:testDebugUnitTest --tests '*GeminiClientTest*' --tests '*CoachRoutinesTest*'`. Expected: compile failure or FAIL.
- [ ] **Step 3: Implement.** `GenerationConfig(maxOutputTokens, responseMimeType: String? = null, responseJsonSchema: JsonObject? = null)` (explicitNulls = false already drops nulls). `SocketTimeoutException` is caught before `IOException`. The parser drops nothing silently that it can keep; a blank `message` with no usable routine throws `CoachError.EmptyAnswer`.
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Commit** `Coach: structured output and routine parsing`.

### Task 2: Storage, building, retry, saving, key errors

**Files:**
- Modify: `Entities.kt` (`CoachMessageEntity.routines: String? = null`), `Daos.kt` (`CoachDao.update`, `CoachDao.get(id)`), `IronlogDatabase.kt` (version 7, `MIGRATION_6_7`: `ALTER TABLE coach_message ADD COLUMN routines TEXT`), `CoachRepository.kt`
- Create: `app/schemas/com.ironlog.app.data.db.IronlogDatabase/7.json` (generated)
- Test: `MigrationTest.kt`, `CoachRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 1.
- Produces: `const val ROUTINE_REQUEST = "Build a routine"`; `CoachRepository.buildRoutines(request: String)`; `retry()` routes by the last question; `suspend fun saveRoutine(messageId: Long, index: Int): Long?` (routine id, null when no exercise is found); `saveKey` throws `CoachError.KeyNotSaved` when the store fails; `CoachError.KeyNotSaved`.

- [ ] **Step 1: Failing tests.** MigrationTest `version6DataSurvivesAndRoutinesIsNull`. CoachRepositoryTest: `buildStoresRequestAndRoutines` (question "Build a routine: 4 days", request carries the schema with "Bench Press (Barbell)" in the enum, answer text is `message`, `routines` decodes to the planned routines), `blankRequestIsJustBuildARoutine`, `retryOfARoutineRequestAsksForRoutines` (first call 503, retry carries `responseJsonSchema`), `unreadableAnswerKeepsTheQuestion`, `laterQuestionsSeeRoutinesAsText` (history turn contains "Bench Press (Barbell)  4 × 8  80 kg", not "{"), `saveRoutineAddsItAtTheEndWithSupersets` (position after existing routines, supersets A,A → same id, sets 4 × reps 8 at 80 kg, rest, notes, `savedAs` stored), `saveFindsRenamedCaseAndSkipsMissing`, `saveWithNothingFoundReturnsNull`, `failingKeyStoreThrowsKeyNotSaved`.
- [ ] **Step 2: Run** `./gradlew -q :app:testDebugUnitTest --tests '*MigrationTest*' --tests '*CoachRepositoryTest*'`. Expected: FAIL (the first migration run also writes 7.json).
- [ ] **Step 3: Implement.** Routine requests use the usual system text plus a short instruction block (plain names from the enum only, supersets as letters, weights in kg from the summary's numbers, at most 7 routines) and `maxOutputTokens = 16384`; a cut-off answer that does not parse says "The answer was cut off. Ask for fewer routines." Saving goes through `RoutineRepository.save` with a `RoutineDraft`.
- [ ] **Step 4: Run** the same command twice. Expected: PASS.
- [ ] **Step 5: Commit** `Coach: build and save routines`.

### Task 3: Coach screen

**Files:**
- Modify: `ui/coach/Coach.kt`, `ui/coach/CoachSettings.kt`
- Test: `ui/CoachScreenTest.kt`, `ui/CoachDialogsTest.kt`

**Interfaces:**
- Consumes: Task 2.
- Produces: `CoachViewModel.build(request)`, `saveRoutine(messageId, index)`, `savedRoutineIds: StateFlow<Set<Long>>`; `BuildRoutineDialog(onBuild: (String) -> Unit, onDismiss)`; `coachErrorText(CoachError.Timeout) == "The answer took too long. Try again."`; `coachErrorText(CoachError.KeyNotSaved)`.

- [ ] **Step 1: Failing tests.** CoachScreenTest: `chipOpensBuildDialogAndCardsShow` (chip → dialog → Build → card with "Upper A" and "Bench Press (Barbell)  4 × 8  80 kg"), `menuOffersBuildARoutine`, `saveRoutineBecomesSaved` (and the routine exists), `deletedRoutineCanBeSavedAgain`, `bubblesSayWhoWrote` (content descriptions start "You: " and "Coach: "), `timeoutShowsTookTooLong`. CoachDialogsTest: `modelPickerShowsAnyFailure` (load throws `IllegalStateException("boom")` → error text shown, "Check key" enabled again), `keyNotSavedShowsError`.
- [ ] **Step 2: Run** `./gradlew -q :app:testDebugUnitTest --tests '*CoachScreenTest*' --tests '*CoachDialogsTest*'`. Expected: FAIL.
- [ ] **Step 3: Implement.** Cards are list items below their answer, in `SurfaceCard`, built like the screen's other cards. A request needing consent waits in the same consent dialog as a question.
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Commit** `Coach: routine cards and fixes`.

### Task 4: Tour, README, release 1.0.0

**Files:** `TourApp.kt` (routine answer when the request has a schema), `ScreenshotTour.kt`, `CoachDialogsTest.kt` (dialog shot), `README.md`

- [ ] **Step 1:** shots `34-coach-build` (dialog), `35-coach-routines`, `36-coach-routine-saved`; run the tour. Expected: all shots written.
- [ ] **Step 2:** README: the feature, what a routine request sends (the exercise names too), the fixes; "What gets sent" mentions the exercise names.
- [ ] **Step 3:** full suite green; signed build `IRONLOG_VERSION_NAME=1.0.0 IRONLOG_VERSION_CODE=14`; cert digest matches.
- [ ] **Step 4: Commit** `Coach routines: README and tour`, push, CI green.
