# Ironlog 1.0.0: supersets, widget, Health Connect, coach-built routines

## Intent

The owner wants Ironlog to reach 1.0.0 with four features in this order: supersets, a home screen
widget, Health Connect, and the coach building routines. Wear OS was considered and dropped (the
owner has no Wear OS watch). The app stays personal: one user, no accounts, no servers of its own.

Each feature ships as a test build the owner can install over the last one, so problems show up on
the real phone early:

| Build | Feature | Version code |
|---|---|---|
| 0.6.0-beta | Supersets | 11 |
| 0.7.0-beta | Home screen widget | 12 |
| 0.8.0-beta | Health Connect | 13 |
| 1.0.0 | Coach builds routines, the four deferred fixes from 0.5, README | 14 |

The owner publishes releases on GitHub; the builder pushes, builds the signed APK and sends it.

## Goals, non-goals, anti-goals

Goals: the four features as described below, each tested, each with screenshots reviewed.

Non-goals: Wear OS; background sync with Health Connect; heart rate, steps or calories; a lock
screen widget; editing a coach-built routine before saving it (it is edited in the routine editor
after saving); moving to the next exercise of a superset automatically.

Anti-goals: anything that sends data without the owner asking (Health Connect is off until switched
on; the coach only sends on a question or a build request); a superset change that loses sets or
history; a widget that shows stale "workout running" after the workout ended.

## Constraints

- Kotlin, Compose Material 3, Room, DataStore, kotlinx.serialization, as today. New dependencies,
  stable only: `androidx.glance:glance-appwidget` and `glance-material3` 1.2.0 (minSdk 23),
  `glance-appwidget-testing` 1.2.0 for tests, `androidx.health.connect:connect-client` 1.1.0
  (minSdk 26, needs compileSdk 36 and AGP 8.9.1 or newer; the project has 36 and 8.13.2).
  `connect-testing` is not used: it pins an alpha client.
- Screens follow the 0.4.0 design: no colour literals, spacing from `Dimens`, text through
  typography roles, shared components (`SurfaceCard`, `SectionHeader`, `ConfirmDialog`, ...).
- Database: version 5 for supersets, version 6 for coach-built routines, each with a migration and
  a migration test; schema JSON committed under `app/schemas`.
- Old backups must keep restoring: new entity fields have defaults.
- Commit trailers as on this branch. No secrets in the repo. The Gemini key rules from 0.5 stand.

## 1. Supersets (0.6.0-beta)

**Data.** `supersetId: Int? = null` on `RoutineExerciseEntity`, `WorkoutExerciseEntity` and the
routine editor's `DraftExercise`. `MIGRATION_4_5` adds the nullable column to `routine_exercise`
and `workout_exercise`.

**Rule.** Exercises with the same non-null `supersetId` that sit next to each other in position
order form one superset. After every change (link, unlink, move, add, remove, replace) the ids are
normalized: only runs of two or more neighbours keep a group, numbered 1, 2, ... in order of
appearance; everything else becomes null. Labels are letters by order of appearance: "Superset A",
"Superset B". Both are pure functions with tests.

**What the owner does.** In the routine editor and in the active workout, an exercise's menu gets
"Superset with next" (when a next exercise exists and is not already in the same group) and
"Remove from superset" (when the exercise is in one). Linking joins this exercise's group with the
next one's. Moving an exercise moves only that exercise; a group that is no longer side by side is
split by the normalize step.

**What the owner sees.** A grouped exercise card shows "Superset A" in accent colour in its header
and an accent bar along its left edge, so the group reads as one block. The same label appears on
the exercises in the workout detail (history).

**Rest timer.** Ticking a set of an exercise in a superset starts the rest timer only when the
exercise is the last of its group; its rest length is that last exercise's rest (or the default).

**Carried everywhere.** Starting a routine, saving a workout as a routine and duplicating a routine
copy the grouping. The backup zip carries it (old backups restore with no supersets). The CSV export
gains a last column "Superset" with the letter.

## 2. Home screen widget (0.7.0-beta)

One resizable widget, about 4 by 2 cells by default, built with Glance:

```
+------------------------------------------+
| This week              3 workouts        |
|  M   T   W   T   F   S   S               |
|  *   .   *   .   *   o   .               |
| Next: Push day                  [Start]  |
+------------------------------------------+
```

- Header: "This week" and the count of finished workouts since Monday (with the weekly goal, if one
  exists: "3 of 4").
- Day strip: Monday to Sunday, a filled accent dot on days with a finished workout, today outlined.
- Bottom row, one of: a workout is running: "Workout running since 18:05" and "Open"; otherwise
  "Next: <routine>" and "Start"; with no routines: "Quick start".
- Next routine: the routine after the one used by the most recent finished workout that came from
  a routine, in the routine list order, wrapping around; if none was used yet, the first routine.
  Pure function with tests.
- Start opens the app with the routine id; the app starts that routine (only when no workout is
  running) and shows the active workout. Open shows the running workout. Quick start starts an
  empty workout.
- Colours: the app's palette with the owner's accent colour; dark or light follows the app's theme
  setting (System follows the phone). Glance cannot use the bundled fonts, so the widget uses the
  system font.
- Updates: after a workout starts, finishes or is discarded, after routines change, and hourly (so
  the day strip turns over shortly after midnight).

## 3. Health Connect (0.8.0-beta)

**Off until switched on.** Settings get a "Health Connect" section: a switch "Sync with Health
Connect", a status line (what is allowed, last sync time) and "Sync now". Switching on checks
availability (if Health Connect is missing or needs an update, a message and a button to the Play
Store) and asks for permissions: write exercise, read and write weight, read body fat. Whatever is
granted works; the rest is shown as not allowed.

**What goes to Health Connect.**
- Each finished workout as a strength training session: start and end time, the workout name as the
  title, and a short text of what was done as notes. Record id `workout-<id>`, version = end time.
  Workouts finished since the last sync are written; on the first sync, all of them. Deleting a
  workout in Ironlog deletes its session there. Edits to old workouts are not resent.
- Each body weight entry logged in Ironlog (only entries typed in Ironlog, not imported ones) as a
  weight record (id `weight-<measurement id>`);
  deleting it deletes it there.

**What comes from Health Connect.** Weight and body fat written by other apps (a smart scale, for
example), since the last sync (first sync: the last 365 days), into the "Body weight" and "Body fat"
measurements (found by name, any letter case, as the Ranks screen does), created if missing
(body weight in the app's unit, body fat in %). Weights are converted between kg and the
measurement's unit (kg or lb) both ways. A reading with the same type and time as an existing entry is
skipped. Ironlog's own records are skipped by their origin.

**When.** When the app opens (if the last sync is older than 15 minutes), after finishing a
workout, after logging measurements, and on "Sync now". Never in the background.

**Structure.** A `HealthGateway` interface (availability, permissions, write, delete, read) with
the real Health Connect implementation and a fake for tests; a `HealthSync` class with the logic,
tested against the fake; record mapping as pure functions. The manifest gets the permissions, the
`<queries>` entry, a small screen explaining what is shared (Android 13 and lower open it through
`androidx.health.ACTION_SHOW_PERMISSIONS_RATIONALE`, Android 14 and newer through an activity-alias
with `VIEW_PERMISSION_USAGE` and `HEALTH_PERMISSIONS`). The README's privacy section covers it.

## 4. Coach builds routines (1.0.0)

**Asking.** The Coach screen gets a suggestion chip "Build me a routine" and a menu item "Build a
routine". Both open a dialog: "What should it be?" with a field (placeholder "4 days, upper/lower,
60 minutes, dumbbells only") and "Build". The same one-time consent as questions applies.

**Request.** The usual instructions, summary and recent conversation, plus the request, with
structured output: `generationConfig.responseMimeType = "application/json"` and
`responseJsonSchema`:

```
{ message: string,
  routines: [ { name: string, notes: string,
                exercises: [ { exercise: <enum of every exercise name in the library>,
                               superset: string | null,   // same letter = same superset
                               sets: integer, reps: integer,
                               weightKg: number | null, restSeconds: integer | null } ] } ] }
```

The enum keeps the model to exercises that exist. Limits (1 to 7 routines, 1 to 12 exercises, 1 to
10 sets, 1 to 50 reps) are checked when parsing, not in the schema, to keep the schema small.

**Stored.** The request as a question ("Build a routine: ..."), the answer as a coach message whose
text is `message`; `coach_message` gains a nullable `routines` column (JSON) in `MIGRATION_5_6`.
For later questions, the routines are sent back as plain text after the message.

**Shown.** Below the coach's text, one card per routine: its name and notes, one line per exercise
("Bench Press (Barbell)  4 × 8  80 kg", superset letters shown), and "Save routine". Saving adds it
at the end of the routine list (supersets included) and the button becomes "Saved", which is kept
across restarts.

## 1.0.0 polish

The four deferred fixes from 0.5: a Keystore failure while saving the key shows an error instead of
closing the app; a timeout says it took too long instead of "No connection"; chat bubbles tell
TalkBack who wrote them; the model picker handles any failure. README for all four features.

## Approaches considered

- **Supersets as a group id on each exercise** (chosen) versus a separate superset table: the id is
  one nullable column, copies along with the exercise, and survives backups; a table needs joins
  and its own backup handling for no gain.
- **Widget with Glance** (chosen) versus classic RemoteViews: Glance is Compose-like, testable with
  its unit test library, and stable; RemoteViews avoids a dependency but is harder to test.
- **Health Connect behind a gateway interface** (chosen) versus calling the client directly or
  using `connect-testing`: the gateway keeps the logic testable without an alpha dependency.
- **Routines through structured output in a separate request** (chosen) versus parsing JSON out of
  chat answers or function calling: structured output with an enum of exercise names gives valid
  routines; parsing chat text breaks on wording; function calling adds a round trip for no gain.

## Left to the builder

Exact layouts within the design system, names of classes and files, test names, widget sizes, how
the routine card lines wrap, and the copy not quoted here.
