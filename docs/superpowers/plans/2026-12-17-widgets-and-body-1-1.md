# Widgets and Body Figure (1.1.0) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A new body figure built from SVG path data (more detailed, better proportions, modern flat look), five home screen widgets with common and own options, tuned for the owner's Xiaomi 14T. Ships as 1.1.0 (code 15).

**Architecture:** `BodyPath.kt` parses a small SVG path subset into commands that become a Compose path, an Android path (widget bitmaps) or polygons (tap tests). `BodyAtlas.kt` holds the silhouette and every muscle part as path data. Widgets share `WidgetOptions` (stored as JSON in each widget's Glance state), a `WidgetFrame`, one options activity, and a Settings section.

**Tech Stack:** Kotlin, Compose M3, Glance 1.2.0 (appwidget, material3, testing), Robolectric 4.16, kotlinx.serialization.

**Spec:** `docs/superpowers/specs/2026-12-17-ironlog-1-1-design.md`

## Global Constraints

- `MuscleGroup` unchanged; database stays version 7; no migration.
- Existing placed widgets must survive: `IronlogWidget` and `IronlogWidgetReceiver` keep their names; a widget without stored options behaves as in 1.0.0.
- minSdk 26: wallpaper colours, the launcher's corner radius and reconfigure are Android 12+ only, with fallbacks (24 dp corners, app colours).
- Background opacity never below 60 % (`SOLID` 1.0, `STRONG` 0.8, `SOFT` 0.6).
- Figure grid stays 100 x 220 per view; public figure API (`BodyFigure`, `muscleAt`, `preferredView`, `FigureMuscles`, `figureShade`, `IntensityLegend`) keeps its signatures.
- Copy: sentence case, no dashes, buttons never upper case.
- Every task that changes what the user sees starts with ui-consistency (`adjusting` for one region, `finding-patterns` for a new screen or widget) and ends with its check; without a separate checker, say it was an author self-check.
- Version 1.1.0, code 15. No model identifiers in commits or code.

## Review Focus

1. A routine or measurement chosen in a widget's options and later deleted: the widget falls back (next routine, body weight) and the options screen says so. Tests in Tasks 5, 6, 7.
2. HyperOS stopped the app overnight: opening the app redraws every widget kind, so the day strip shows today. Test in Task 4.
3. Phone text size 1.3 at each widget's smallest size: names end with an ellipsis, nothing is cut mid-line. Pictures in Task 8, `maxLines` asserted in Tasks 4, 6, 7.
4. A tap between two muscles or on a neutral part (neck, hand): the nearest muscle within 4 grid units, else nothing. Test in Task 2.
5. A "This week" widget placed under 1.0.0 (no stored options) looks and acts as before after the update. Test in Task 4.

---

### Task 1: Path data parser

**Files:**
- Create: `app/src/main/java/com/ironlog/app/ui/body/BodyPath.kt`
- Test: `app/src/test/java/com/ironlog/app/ui/body/BodyPathTest.kt`

**Interfaces:**
- Produces:
  - `sealed interface PathCmd` with `Move(x, y)`, `Line(x, y)`, `Cubic(x1, y1, x2, y2, x, y)`, `Quad(x1, y1, x, y)`, `data object Close` (all `Float`, absolute).
  - `fun parsePathData(data: String): List<PathCmd>`: commands `M m L l H h V v C c Q q Z z`, relative turned absolute, numbers separated by spaces or commas; anything else throws `IllegalArgumentException`.
  - `fun List<PathCmd>.mirroredX(width: Float = 100f): List<PathCmd>`
  - `fun List<PathCmd>.toComposePath(scale: Float, origin: Offset): androidx.compose.ui.graphics.Path`
  - `fun List<PathCmd>.toAndroidPath(scale: Float, dx: Float, dy: Float): android.graphics.Path`
  - `fun List<PathCmd>.flatten(stepsPerCurve: Int = 8): List<List<Offset>>` (one polygon per subpath)
  - `fun List<List<Offset>>.containsPoint(x: Float, y: Float): Boolean` (even odd)
  - `fun List<List<Offset>>.distanceTo(x: Float, y: Float): Float` (to the nearest edge; 0 inside)

- [ ] **Step 1: Write the failing tests**
  - `relativeCommandsBecomeAbsolute`: `parsePathData("m10 10 l5 0 v5 h-5 z")` == `[Move(10,10), Line(15,10), Line(15,15), Line(10,15), Close]`.
  - `curvesFlattenThroughTheirEnds`: `parsePathData("M0 0 C10 0 10 10 0 10 Z").flatten(4)` first polygon starts at (0,0), contains (0,10), has 5 points.
  - `unknownCommandThrows`: `parsePathData("M0 0 A1 1 0 0 1 2 2")` throws.
  - `holesUseEvenOdd`: square 0..10 with inner square 3..7 → `containsPoint(1,1)` true, `(5,5)` false.
  - `distanceIsZeroInsideAndToTheEdgeOutside`: square 0..10 → `distanceTo(5,5) == 0f`, `distanceTo(13,5) == 3f`.
  - `mirrorFlipsX`: `parsePathData("M10 0 L20 5").mirroredX()` == `[Move(90,0), Line(80,5)]`.
- [ ] **Step 2: Run** `./gradlew -q :app:testDebugUnitTest --tests '*BodyPathTest*'`. Expected: FAIL (unresolved references).
- [ ] **Step 3: Implement** `BodyPath.kt` with the interfaces above. A tokenizer over letters and numbers (including `-` and `.` starts); curves flattened by evaluating the Bezier at `stepsPerCurve` even steps.
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5: Commit** `Body figure: path data parser`.

### Task 2: The body atlas

**Files:**
- Create: `app/src/main/java/com/ironlog/app/ui/body/BodyAtlas.kt`
- Test: `app/src/test/java/com/ironlog/app/ui/body/BodyAtlasTest.kt`, `app/src/test/java/com/ironlog/app/ui/body/BodyAtlasPictureTest.kt`

**Interfaces:**
- Consumes: Task 1.
- Produces:
  - `data class BodyPart(val view: FigureView, val muscle: MuscleGroup?, val name: String, val data: String, val mirror: Boolean = true)`; `muscle == null` is a neutral part (neck, serratus, hands, knees, shins, feet).
  - `val BodySilhouettes: Map<FigureView, String>` (one closed path per view, symmetric).
  - `val BodyParts: List<BodyPart>`
  - `fun partsOf(view: FigureView): List<ShapedPart>`, where `data class ShapedPart(val part: BodyPart, val cmds: List<PathCmd>, val polygons: List<List<Offset>>)` (mirrored copies already expanded; parsed once, lazily).
  - `fun atlasMuscleAt(view: FigureView, x: Float, y: Float): MuscleGroup?`: inside a muscle part wins; else the nearest muscle part within 4 grid units; neutral parts and empty space give null.

- [ ] **Step 1: Write the failing tests** (`BodyAtlasTest`)
  - `everyTrackedMuscleHasParts`: muscles with parts == `MuscleGroup.entries - FULL_BODY - CARDIO - OTHER`; each has a part in `preferredView(it)`.
  - `partsStayInsideTheGrid`: every flattened point has x in 0..100 and y in 0..220.
  - `musclesDoNotOverlap`: on a 0.5 unit sample grid per view, no point is inside parts of two different muscles.
  - `musclesLieOnTheBody`: every muscle part's centroid is inside its view's silhouette.
  - `everyMusclePartIsTappable`: `atlasMuscleAt(view, centroid) == part.muscle` for each muscle part.
  - `neutralPartsPickNothing`: centroid of each hand and foot part gives null.
  - `tapsBetweenMusclesPickTheNearest`: the midpoint of the gap between the front quads' outer and middle parts gives `QUADS`; a point 10 units outside the silhouette gives null.
  - `moreDetailThanBefore`: front has at least 30 muscle parts and back at least 26, mirrored copies counted.
- [ ] **Step 2: Run** `./gradlew -q :app:testDebugUnitTest --tests '*BodyAtlasTest*'`. Expected: FAIL.
- [ ] **Step 3: Author the atlas.** Landmarks in grid units (y down): head 4..31, chin 31, shoulder line 44 (x 24..76), nipples 62, navel 92, crotch 112, knees 160, ankles 206, soles 216; elbows y 88, wrists y 114, fingertips y 128; arms leave a 2 to 3 unit gap to the torso below the armpit. Parts as listed in the spec, right side authored and mirrored. Muscle parts leave 0.8 units between them (the gap is the silhouette showing through).
- [ ] **Step 4: Picture loop.** `BodyAtlasPictureTest` (gated by `ironlog.screenshots`, `GraphicsMode.NATIVE`) draws each view at 600 x 1320 px with the silhouette grey and each muscle a distinct hue, writing `50-figure-front.png`, `51-figure-back.png`, and both views at 56 dp tall as `52-figure-small.png`. Look at them and correct the path data until: the outline reads as a body (no bean shapes, no floating head or hands), proportions match the landmarks, left and right match, and at 56 dp the chest, abs, quads and shoulders are still told apart.
- [ ] **Step 5: Run** `./gradlew -q :app:testDebugUnitTest --tests '*BodyAtlas*' -Pscreenshots`. Expected: PASS, three pictures written.
- [ ] **Step 6: Commit** `Body figure: new atlas`.

### Task 3: Draw the new figure, in the app and as a bitmap

**Files:**
- Modify: `app/src/main/java/com/ironlog/app/ui/body/BodyFigure.kt` (drop the old polygons; draw from the atlas)
- Create: `app/src/main/java/com/ironlog/app/ui/body/BodyBitmap.kt`
- Test: existing figure and statistics tests; `app/src/test/java/com/ironlog/app/ui/body/BodyBitmapTest.kt`; `BodyFigureStyleTest.kt`

**Interfaces:**
- Consumes: Tasks 1 and 2.
- Produces:
  - `BodyFigure(...)` with its 1.0.0 signature; `muscleAt` delegates to `atlasMuscleAt`; `FigureMuscles` is derived from the atlas.
  - `fun partAlpha(muscle: MuscleGroup?, selected: MuscleGroup?): Float` (1 when nothing is selected or it is the selected one, else 0.6).
  - `fun detailed(heightDp: Float): Boolean` (true from 120 dp).
  - `data class FigureColors(val body: Int, val untrained: Int, val accent: Int, val gap: Int)`
  - `fun renderBodyBitmap(intensity: Map<MuscleGroup, Float>, views: List<FigureView>, widthPx: Int, heightPx: Int, colors: FigureColors): Bitmap` (views side by side, aspect kept, centred).

- [ ] **Step 0:** `ui-consistency:adjusting` for the figure region of Statistics, Exercise detail and Exercise list.
- [ ] **Step 1: Write the failing tests**
  - `BodyFigureStyleTest.selectionDimsTheOthers`: `partAlpha(CHEST, null) == 1f`, `partAlpha(CHEST, CHEST) == 1f`, `partAlpha(LATS, CHEST) == 0.6f`, `partAlpha(null, CHEST) == 0.6f`.
  - `BodyFigureStyleTest.smallFiguresDropTheGaps`: `detailed(56f) == false`, `detailed(120f) == true`.
  - `BodyBitmapTest.trainedMuscleTakesTheAccent` (NATIVE graphics): render `{CHEST: 1f}` front at 300 x 660; pixel at the chest part's centroid equals `figureShade(untrained, accent, 1f)` as ARGB; pixel at a quads centroid equals `untrained`.
  - `BodyBitmapTest.bothViewsFitSideBySide`: render both at 400 x 440; leftmost and rightmost non transparent columns lie inside 0..400 and the middle column is transparent.
- [ ] **Step 2: Run** `./gradlew -q :app:testDebugUnitTest --tests '*BodyFigureStyle*' --tests '*BodyBitmap*'`. Expected: FAIL.
- [ ] **Step 3: Implement.** Compose: silhouette in `surfaceContainerHigh`; muscle parts filled with their animated shade times `partAlpha`; when `detailed`, neutral parts in `surfaceContainerHighest` with the same gap; when not, parts of one muscle are drawn with a 0.8 unit stroke of their own colour so inner gaps close; selected muscle gets a 2 dp accent outline. Bitmap: same drawing on `android.graphics.Canvas` with `toAndroidPath`, no animation, no selection.
- [ ] **Step 4: Run** `./gradlew -q :app:testDebugUnitTest --tests '*Body*' --tests '*Statistic*' --tests '*Muscle*' --tests '*Exercise*'`. Expected: PASS (existing tests unchanged except where they named old polygon internals; such a change is a ledgered ruling).
- [ ] **Step 5: Shots.** Run the tour (`rm -rf app/build/screenshots && ./gradlew -q :app:testDebugUnitTest --tests '*ScreenshotTour*' --tests '*BodyAtlasPictureTest*' -Pscreenshots`); look at 13, 13b, the exercise detail and list shots and 50 to 52 (now in real colours). Expected: the figure reads as a body at every size; fix path data or drawing until it does. Close with the ui-consistency check.
- [ ] **Step 6: Commit** `Body figure: draw the new atlas`.

### Task 4: Widget options, frame, and "This week"

**Files:**
- Create: `app/src/main/java/com/ironlog/app/widget/WidgetOptions.kt`, `app/src/main/java/com/ironlog/app/widget/WidgetFrame.kt`
- Modify: `IronlogWidget.kt`, `WidgetSnapshot.kt` (streak), `WidgetUpdates.kt`, `MainActivity.kt` (`onStart` redraws), `res/xml/ironlog_widget_info.xml`
- Test: `WidgetOptionsTest.kt`, `GoalStreakTest.kt`, `WidgetContentTest.kt`, `WidgetUpdatesTest.kt`, `WidgetPictureTest.kt`

**Interfaces:**
- Produces:
  - `enum class WidgetTheme { APP, LIGHT, DARK, WALLPAPER }`, `enum class WidgetBackground(val alpha: Float) { SOLID(1f), STRONG(0.8f), SOFT(0.6f) }`, `enum class WidgetAccent { APP, WALLPAPER }`
  - `@Serializable data class CommonOptions(val theme: WidgetTheme = APP, val background: WidgetBackground = SOLID, val accent: WidgetAccent = APP)`
  - `@Serializable sealed interface WidgetOptions { val common: CommonOptions }` with `WeekOptions(common, bottom: WeekBottom = NEXT_ROUTINE, streak: Boolean = true)`, `StartOptions(common, routine: RoutineChoice = RoutineChoice.Next)`, `MuscleOptions(common, days: Int = 7, views: FigureViews = BOTH)`, `LastWorkoutOptions(common)`, `MeasurementOptions(common, typeId: Long? = null, days: Int = 30)`; `enum class WeekBottom { NEXT_ROUTINE, QUICK_START, NOTHING }`; `sealed interface RoutineChoice { Next; Empty; Fixed(id: Long) }`; `enum class FigureViews { BOTH, FRONT, BACK }`
  - `enum class WidgetKind(val title: String)` WEEK "This week", START "Start", MUSCLES "Muscles", LAST_WORKOUT "Last workout", MEASUREMENT "Measurement"; `fun WidgetKind.defaults(): WidgetOptions`; `fun WidgetKind.widget(): GlanceAppWidget`; `fun WidgetKind.receiver(): Class<out GlanceAppWidgetReceiver>`
  - `fun decodeOptions(kind: WidgetKind, json: String?): WidgetOptions` (null or unreadable gives `kind.defaults()`), `fun encodeOptions(options: WidgetOptions): String`
  - `suspend fun readOptions(context: Context, id: GlanceId, kind: WidgetKind): WidgetOptions`, `suspend fun writeOptions(context: Context, id: GlanceId, options: WidgetOptions)` (Glance `PreferencesGlanceStateDefinition`, key `options`)
  - `fun goalStreak(weekCounts: List<Int>, goal: Int?): Int` (oldest first, this week last; this week counts only once it met the goal; no goal gives 0)
  - `@Composable fun WidgetFrame(options: CommonOptions, onClick: Action?, content: @Composable ColumnScope.() -> Unit)`, `@Composable fun PillButton(text: String, onClick: Action)`
  - `suspend fun updateAllWidgets(context: Context)` (every `WidgetKind`)

- [ ] **Step 0:** `ui-consistency:finding-patterns` for the widget family (the existing widget is the reference).
- [ ] **Step 1: Write the failing tests**
  - `WidgetOptionsTest.everyKindRoundTrips`: for each kind, `decodeOptions(kind, encodeOptions(sample)) == sample` with non default values.
  - `WidgetOptionsTest.missingOrBrokenGivesDefaults`: `decodeOptions(WEEK, null) == WeekOptions()`, same for `"{"`.
  - `WidgetOptionsTest.noBackgroundBelow60`: `WidgetBackground.entries.minOf { it.alpha } == 0.6f`.
  - `GoalStreakTest`: `goalStreak([4,4,3,4,5], 4) == 2`; `goalStreak([4,4,2], 4) == 2` (this week not done yet); `goalStreak([4,4,4], null) == 0`.
  - `WidgetContentTest.oldWidgetLooksAsBefore`: content with `WeekOptions()` shows "Next: Pull day" and "Start" (Review Focus 5).
  - `WidgetContentTest.bottomRowCanBeHidden`: `bottom = NOTHING` shows no "Start" and no "Quick start".
  - `WidgetContentTest.streakShows`: streak 3 shows "3 weeks in a row"; streak 0 shows nothing about it.
  - `WidgetContentTest.routineNameIsOneLine`: the routine name text has `maxLines = 1`.
  - `WidgetUpdatesTest.openingTheAppRedrawsEveryKind`: a fake updater records kinds; `MainActivity.onStart` (Robolectric) records all five (Review Focus 2).
- [ ] **Step 2: Run** `./gradlew -q :app:testDebugUnitTest --tests '*WidgetOptions*' --tests '*GoalStreak*' --tests '*WidgetContent*' --tests '*WidgetUpdates*'`. Expected: FAIL.
- [ ] **Step 3: Implement.** Frame: `cornerRadius(android.R.dimen.system_app_widget_background_radius)` on 31+, else 24 dp; background colour with the option's alpha; theme and accent pick `ColorProviders` (wallpaper only on 31+, else app). `PillButton` is a rounded `Box` with `Text`, never `Button` (it upper-cases). "This week" gains the options; `SizeMode.Responsive` with sizes 180x60, 250x110, 320x110, 320x180 (dp). Updater: `startWidgetUpdates` and `MainActivity.onStart` call `updateAllWidgets` (through a replaceable function for the test).
- [ ] **Step 4: Run** the same command. Expected: PASS. Then `./gradlew -q :app:testDebugUnitTest --tests '*Widget*'`. Expected: PASS.
- [ ] **Step 5: Pictures.** Regenerate 40 to 43 and add `40b-week-soft` (60 % background, streak on). Look at them: rounded, sentence case button, no clipped text.
- [ ] **Step 6: Commit** `Widgets: options, frame and This week`.

### Task 5: Options screen, Settings section, Xiaomi note

**Files:**
- Create: `app/src/main/java/com/ironlog/app/widget/WidgetConfigActivity.kt`, `app/src/main/java/com/ironlog/app/ui/widgets/WidgetSettings.kt`
- Modify: `AndroidManifest.xml` (activity with `APPWIDGET_CONFIGURE`), every widget info xml (`android:configure`, `android:widgetFeatures="reconfigurable|configuration_optional"`), `ui/profile/Profile.kt` (section after Health Connect)
- Test: `WidgetOptionsScreenTest.kt`, `WidgetSettingsTest.kt`

**Interfaces:**
- Consumes: Task 4.
- Produces:
  - `@Composable fun WidgetOptionsScreen(kind: WidgetKind, options: WidgetOptions, routines: List<NextRoutine>, measurements: List<MeasurementTypeEntity>, onSave: (WidgetOptions) -> Unit, onCancel: () -> Unit)`
  - `fun missingChoiceText(options: WidgetOptions, routines: List<NextRoutine>, measurements: List<MeasurementTypeEntity>): String?` ("The chosen routine was deleted. The widget starts the next routine." / "The chosen measurement was deleted. The widget shows body weight.")
  - `fun isXiaomiFamily(manufacturer: String, brand: String): Boolean` (xiaomi, redmi, poco; any case)
  - `@Composable fun WidgetSettingsSection(placed: List<PlacedWidget>, canPin: Boolean, xiaomi: Boolean, onEdit: (PlacedWidget) -> Unit, onAdd: (WidgetKind) -> Unit, onOpenAppSettings: () -> Unit)`, `data class PlacedWidget(val appWidgetId: Int, val kind: WidgetKind, val summary: String)`

- [ ] **Step 0:** `ui-consistency:finding-patterns` (the options screen is a new screen; Settings sections are its family, Health Connect the reference).
- [ ] **Step 1: Write the failing tests**
  - `WidgetOptionsScreenTest.pickingABackgroundSavesIt`: WEEK, click "60 %", "Save" → `onSave` gets `common.background == SOFT`.
  - `WidgetOptionsScreenTest.startOffersRoutines`: START with routines Push, Pull → options "Next in order", "Empty workout", "Push", "Pull"; picking "Pull" saves `Fixed(pullId)`.
  - `WidgetOptionsScreenTest.deletedChoiceIsExplained` (Review Focus 1): `StartOptions(routine = Fixed(99))` with no routine 99 shows the deleted routine text; same for a measurement.
  - `WidgetOptionsScreenTest.wallpaperOnlyFrom12`: at `sdk = [30]` no "Wallpaper colours" option; at 34 it is there.
  - `WidgetSettingsTest.xiaomiFamily`: `isXiaomiFamily("Xiaomi","Xiaomi")`, `("Xiaomi","Redmi")`, `("Xiaomi","POCO")` true; `("Google","google")` false.
  - `WidgetSettingsTest.noteOnlyOnXiaomi`: `xiaomi = true` shows "Open app settings"; false does not.
  - `WidgetSettingsTest.withoutPinningSaysWhereToLook`: `canPin = false` shows "Long press the home screen, then Widgets, then Ironlog."; true shows "Add to home screen" per kind.
- [ ] **Step 2: Run** `./gradlew -q :app:testDebugUnitTest --tests '*WidgetOptionsScreen*' --tests '*WidgetSettings*'`. Expected: FAIL.
- [ ] **Step 3: Implement.** The activity reads `EXTRA_APPWIDGET_ID`, finds the kind from `AppWidgetManager.getAppWidgetInfo(id).provider.className`, sets `RESULT_CANCELED` first, saves through `writeOptions`, redraws that widget, returns `RESULT_OK`. Settings lists placed widgets from `AppWidgetManager.getAppWidgetIds` per receiver; "Add to home screen" uses `requestPinAppWidget`; "Open app settings" opens `ACTION_APPLICATION_DETAILS_SETTINGS`.
- [ ] **Step 4: Run** the same command. Expected: PASS.
- [ ] **Step 5:** Options screen shots in the dialog test pattern if it has a text field (it has none planned; then in the tour as 09g and 09h). Close with the ui-consistency check.
- [ ] **Step 6: Commit** `Widgets: options screen and Settings section`.

### Task 6: Start and Last workout widgets

**Files:**
- Create: `widget/StartWidget.kt`, `widget/LastWorkoutWidget.kt`, `res/xml/start_widget_info.xml`, `res/xml/last_workout_widget_info.xml`
- Modify: `LaunchRequest.kt` (`OpenWorkout`), `MainActivity.kt` (route it), `AndroidManifest.xml`, `res/values/strings.xml`
- Test: `LaunchRequestTest.kt`, `StartStateTest.kt`, `LastWorkoutTest.kt`, `StartContentTest.kt`, `LastWorkoutContentTest.kt`, `WidgetPictureTest.kt`

**Interfaces:**
- Consumes: Task 4 (`WidgetFrame`, `PillButton`, options), `NextRoutine`, `nextRoutineId`.
- Produces:
  - `LaunchRequest.OpenWorkout(id: Long)` encoded `workout:<id>`
  - `data class StartState(val runningSince: Long?, val routine: NextRoutine?, val empty: Boolean, val missingChoice: Boolean)`; `fun startState(choice: RoutineChoice, routines: List<NextRoutine>, lastUsed: Long?, runningSince: Long?): StartState`
  - `data class LastWorkout(val id: Long, val name: String, val endedAt: Long, val durationMs: Long, val sets: Int, val volumeKg: Double, val records: Int)`; `fun lastWorkoutOf(workouts: List<WorkoutWithExercises>): LastWorkout?` (newest finished workout; records = its sets that beat every earlier set of the same exercise, worked out with `computeRecords` over the workouts before it)

- [ ] **Step 1: Write the failing tests**
  - `LaunchRequestTest.workoutRoundTrips`: `LaunchRequest.parse("workout:12") == OpenWorkout(12)` and back.
  - `StartStateTest.fixedRoutineDeletedFallsBack`: `Fixed(99)` with routines [1, 2], last used 1 → routine 2, `missingChoice` true.
  - `StartStateTest.runningWins`: running since T → `runningSince == T` whatever the choice.
  - `StartStateTest.emptyChoice`: `Empty` → `empty` true, routine null.
  - `LastWorkoutTest.noWorkouts`: empty list → null.
  - `LastWorkoutTest.countsSetsVolumeAndRecords`: one finished workout with 3 sets of 100 kg x 5, one a new best → sets 3, volume 1500.0, records 1.
  - `StartContentTest`: running shows "Running since 18:05"; routine shows its name with `maxLines = 1`; empty shows "Empty workout".
  - `LastWorkoutContentTest`: shows name, "56 min", "1,500 kg", "1 record"; no workouts shows "No workouts yet".
- [ ] **Step 2: Run** `./gradlew -q :app:testDebugUnitTest --tests '*LaunchRequest*' --tests '*StartState*' --tests '*LastWorkout*' --tests '*StartContent*'`. Expected: FAIL.
- [ ] **Step 3: Implement.** Start: target 2 x 1 (min 110 x 40 dp, resize to 1 x 1 and 2 x 2), responsive 60x60 (icon only), 110x40, 110x110. Last workout: target 4 x 2, down to 2 x 2. Both wrapped in `WidgetFrame`, read options, and are added to `WidgetKind` and `updateAllWidgets`.
- [ ] **Step 4: Run** the same command plus `--tests '*Widget*'`. Expected: PASS.
- [ ] **Step 5: Pictures** `44-start`, `45-start-running`, `46-last-workout`, `47-last-workout-small`. Look at them.
- [ ] **Step 6: Commit** `Widgets: Start and Last workout`.

### Task 7: Muscles and Measurement widgets

**Files:**
- Create: `widget/MusclesWidget.kt`, `widget/MeasurementWidget.kt`, `widget/Sparkline.kt`, `res/xml/muscles_widget_info.xml`, `res/xml/measurement_widget_info.xml`
- Modify: `LaunchRequest.kt` (`OpenStatistics`, `OpenMeasurement`), `MainActivity.kt`, `AndroidManifest.xml`, `strings.xml`
- Test: `MuscleWidgetDataTest.kt`, `MeasurementStateTest.kt`, `SparklineTest.kt`, `MusclesContentTest.kt`, `MeasurementContentTest.kt`, `WidgetPictureTest.kt`

**Interfaces:**
- Consumes: Task 3 `renderBodyBitmap`, `FigureColors`; `muscleSets`; Task 4.
- Produces:
  - `LaunchRequest.OpenStatistics` (`stats`), `LaunchRequest.OpenMeasurement(typeId: Long)` (`measure:<id>`)
  - `fun muscleIntensity(workouts: List<WorkoutWithExercises>, now: Long, days: Int, zone: ZoneId): Map<MuscleGroup, Float>` (sets per muscle in the period divided by the largest)
  - `fun topMuscles(intensity: Map<MuscleGroup, Float>, n: Int = 3): List<MuscleGroup>`
  - `fun widgetView(views: FigureViews, intensity: Map<MuscleGroup, Float>, wide: Boolean): List<FigureView>` (narrow BOTH picks the view with more summed intensity)
  - `data class MeasurementState(val name: String, val unit: String, val latest: Double?, val change: Double?, val values: List<Double>, val missingChoice: Boolean)`; `fun measurementState(options: MeasurementOptions, types: List<MeasurementTypeEntity>, values: List<MeasurementEntity>, now: Long, weightUnit: WeightUnit): MeasurementState`
  - `fun renderSparkline(values: List<Double>, widthPx: Int, heightPx: Int, color: Int): Bitmap`

- [ ] **Step 1: Write the failing tests**
  - `MuscleWidgetDataTest.onlyThePeriodCounts`: a workout 10 days ago is ignored at 7 days, counted at 30.
  - `MuscleWidgetDataTest.topThreeInOrder`.
  - `MuscleWidgetDataTest.narrowBothPicksTheBusierView`: only LATS trained → `[BACK]`; wide → `[FRONT, BACK]`.
  - `MeasurementStateTest.deletedTypeFallsBackToBodyWeight` (Review Focus 1).
  - `MeasurementStateTest.changeOverThePeriod`: 80.0 thirty five days ago, 81.0 twenty days ago, 79.5 today, 30 days → change -1.5, values [81.0, 79.5].
  - `MeasurementStateTest.noValues`: latest null, the widget says "No entries yet".
  - `SparklineTest.oneValueDrawsADot` and `flatLineStaysInside` (NATIVE graphics, no pixel outside the bitmap's middle rows for equal values).
  - `MusclesContentTest`: 4 x 2 shows the three top muscle labels; 2 x 2 shows none; nothing trained shows "No sets in the last 7 days".
  - `MeasurementContentTest`: "79.5 kg", "-1.5 kg in 30 days", name with `maxLines = 1`.
- [ ] **Step 2: Run** `./gradlew -q :app:testDebugUnitTest --tests '*MuscleWidgetData*' --tests '*MeasurementState*' --tests '*Sparkline*' --tests '*MusclesContent*' --tests '*MeasurementContent*'`. Expected: FAIL.
- [ ] **Step 3: Implement.** Muscles: bitmap from `renderBodyBitmap` sized to the widget's `LocalSize` times density, colours from the widget's theme; target 2 x 2, up to 4 x 2. Measurement: target 2 x 2, from 2 x 1 (value only) to 4 x 2 (value, change, sparkline). Added to `WidgetKind` and `updateAllWidgets`; measurement changes also trigger redraws.
- [ ] **Step 4: Run** the same command plus `--tests '*Widget*'`. Expected: PASS.
- [ ] **Step 5: Pictures** `48-muscles`, `48b-muscles-wide`, `49-measurement`, `49b-measurement-small`. Look at them.
- [ ] **Step 6: Commit** `Widgets: Muscles and Measurement`.

### Task 8: Xiaomi 14T sizes, tour, README, release 1.1.0

**Files:** `WidgetPictureTest.kt`, `ScreenshotTour.kt`, `README.md`

- [ ] **Step 1: Sizes.** `WidgetPictureTest` renders every widget at its smallest and target size for a 393 dp and a 443 dp wide screen, each at font scale 1.0 and 1.3 (`14t-<widget>-<size>-<scale>.png`). Look at all of them. Expected: no text cut mid-line, no overlapping, corners round.
- [ ] **Step 2: Tour.** Settings > Home screen widgets as `09g-settings-widgets`, an options screen as `09h-widget-options`. Run the tour; expected: all shots written.
- [ ] **Step 3: README.** The five widgets, their options, the Xiaomi note (Autostart, battery "No restrictions"), the new figure; Tests section names the new picture tests.
- [ ] **Step 4: Verify.** Full suite `./gradlew -q testDebugUnitTest` (expected 0 failures); signed build with `IRONLOG_VERSION_NAME=1.1.0 IRONLOG_VERSION_CODE=15`; `apksigner` digest d824d8b0…f331; `aapt2 dump badging` shows code 15; the APK lists five widget receivers.
- [ ] **Step 5: Commit** `1.1.0: README and tour`, push, CI green.

## Execution

Inline, as in earlier rounds, with the ledger in `.superpowers/sdd/2026-12-17-widgets-and-body-1-1/`. Tasks 1 to 3 (figure) and 4 to 7 (widgets) only meet at `renderBodyBitmap` (Task 3, used in Task 7). Final review is a self-review unless the owner asks for a reviewer agent.
