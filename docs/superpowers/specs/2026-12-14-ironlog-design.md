# Ironlog: personal workout tracker for Android

## Intent

A workout logger in the spirit of Hevy, built for one person. Reasons, in the owner's words:
no paywall, and the freedom to customize. It runs only on Android and only for the owner.

Success: logging a gym session is as fast as in Hevy, every feature is free, and the owner can
change anything (inside the app through settings, and in the code because it is small and plain).

## Goals

- Fast logging during a workout: sets with weight and reps, "previous" values, rest timer.
- Routines (workout templates) that pre-fill a session.
- Exercise library with built-in exercises plus custom ones.
- History of past workouts, per-exercise progress charts and personal records.
- Customization in the app: units, theme, accent color, rest times, keep screen on.
- Data never lost: everything is written to the database as you type, plus file backup/restore.

## Non-goals

- Social feed, followers, accounts, cloud sync, Play Store release, iOS.
- AI coaching, programs marketplace, wearables.

## Anti-goals

- Any lock, upsell or limit on number of routines or history.
- Losing a workout in progress because Android killed the app.

## Constraints

- Android only, sideloaded APK. Updates must install over the previous version without losing
  data, so every release build is signed with the same key. The repo is public, so the key is
  never committed: the build reads it from `IRONLOG_KEYSTORE_FILE` and
  `IRONLOG_KEYSTORE_PASSWORD` (GitHub Actions secrets in CI). Debug builds use the package
  `com.ironlog.app.debug` so they install next to the real app.
- No emulator in the build environment; UI is checked with JVM screenshot tests.

## Approaches considered

1. **Native Kotlin + Jetpack Compose + Room (chosen).** Best Android integration (notifications,
   alarms, file picker), smallest and fastest app, one language. Fits "Android only".
2. Flutter. Cross-platform is the main benefit, which is not wanted here; adds Dart and a second
   ecosystem for platform features.
3. React Native / web app (PWA). Weaker offline storage and notification handling for a rest timer.

## Design

### Screens (bottom navigation: Workout, History, Exercises, Profile)

- **Workout:** "Start empty workout", list of routines (start, edit, duplicate, delete),
  "New routine". When a workout is running, a bar at the bottom shows its name and duration and
  resumes it.
- **Active workout:** live duration, workout name, list of exercise cards. Each card: exercise
  name, note field, set table `SET | PREVIOUS | KG | REPS | ✓`. Tapping the set number opens a menu:
  set type (normal, warm-up W, drop D, failure F) or delete. Ticking a set fills empty fields from
  "previous" and starts the rest timer. Exercise menu: reorder,
  replace, remove, rest time. Bottom: rest timer bar (-15s, +15s, skip). Finish shows a summary
  (duration, volume, sets, new records). Discard asks for confirmation.
- **Exercise picker:** search + muscle group filter, multi-select, create custom exercise.
- **Routine editor:** name, exercises with planned sets (weight/reps optional).
- **History:** finished workouts grouped by month with duration, volume, records. Detail view;
  past workouts can be edited with the same editor, saved as a routine, or deleted.
- **Exercises:** library with search/filter; detail page with records (heaviest weight, best
  estimated 1RM, best set volume, most reps), charts over time, and past sessions. Custom
  exercises can be edited/deleted; any exercise can have its own rest time.
- **Profile:** totals, workouts per week chart, streak; Settings: units (kg/lb), theme
  (system/light/dark), accent color, dynamic color, default rest time, keep screen on,
  rest timer on/off, exact alarms, backup export/import (JSON file). Sound is set per channel in Android settings.

### Data

Room database. Tables: exercise, routine, routine_exercise, routine_set, workout,
workout_exercise, workout_set. A workout with no end time is the one in progress (at most one).
Weights are stored in kg; the display unit converts. Estimated 1RM uses Epley
(`w * (1 + reps / 30)`, reps = 1 gives `w`). Volume = sum of weight × reps of completed
non-warm-up sets. Settings in DataStore.

### Rest timer

A countdown notification (system chronometer) plus an alarm at the end time that posts a
"Rest over" notification with vibration. Uses exact alarms when the permission is granted,
otherwise a normal alarm. While the app is open, the in-app bar counts down and vibrates.

### Delivery

GitHub Actions runs the unit tests and builds an APK on every push (downloadable from the run);
a push publishes nothing. The owner decides releases: publishing a GitHub release with a tag such
as `v0.1.0-beta` (marked as pre-release for betas) builds the APK signed with the owner's key and
attaches it to that release. The tag without its `v` is the version name; the run number is the
version code, so every APK installs over the previous one. A release without the signing secrets
fails rather than attach an APK that would not install as an update. Release builds are not
shrunk with R8: size does not matter for one phone, and there is no device in CI to catch an R8
crash. The Robolectric runtime jar comes from Google's mirror of Maven Central, because Maven
Central rate-limits that 150 MB download.

## Builder's calls (made without asking, by request of the owner)

- App name "Ironlog", package `com.ironlog.app`, minSdk 26 (Android 8), dark theme first.
- About 100 built-in exercises.
- Not in v1: supersets, plate calculator, body measurements, CSV export, home screen widget.
