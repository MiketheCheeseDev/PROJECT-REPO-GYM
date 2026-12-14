# Muscles, goals, ranks and motion

Third round for Ironlog, after 0.2.0-beta. Requested by the owner (the only user):

- "Overwork of the exercises, maybe also show what muscle groups are being trained"
- "Overwork of the animations"
- "A more detailed body in the statistics side"
- "A rank system maybe or like a goal system": goals definitely, ranks too if they fit.

Approved as proposed in the conversation; ranks were left to the builder's judgement and are in.

## Intent

Make the app feel finished and motivating: see at a glance what each exercise trains, see a body
detailed enough that back, shoulders and core are not one blob, set targets and watch progress
towards them, and get small, quick motion that confirms actions without slowing logging down.

## Goals

1. Finer muscles in the data (about 18), so the body and statistics can tell lats from traps.
2. A more anatomical front and back figure, tappable in statistics.
3. Exercises show their muscles visually: list thumbnail, detail card, editor preview.
4. Goals the user sets: workouts per week, lift targets, body measurement targets.
5. Strength ranks for the main barbell lifts, relative to body weight.
6. Motion across the app: screen transitions, set ticks, list changes, charts, celebrations.

## Non-goals

- No social comparison, no online standards, no accounts. Ranks use fixed, local thresholds.
- No XP or points for app usage. Ranks reflect strength, goals reflect the user's own targets.
- No new tabs. Goals and ranks live on Profile.

## Anti-goals

- Motion that delays input. Nothing blocks a tap; every transition is under 300 ms.
- Losing or silently changing data on upgrade. Old databases and old backups must keep working.
- A body figure that copies another app's artwork. It is drawn here, from scratch.

## Constraints

- Room database goes from version 2 to 3 with a written migration (enum names change).
- Backups from 0.1.0 (JSON) and 0.2.0 (zip) restore into 0.3.0 with old muscle names mapped.
- Kotlin, Compose, Material 3 as before; no new libraries.
- Follows the ui-consistency checklist already used (Scaffold + TopAppBar, cards on
  surfaceContainer, shared SectionHeader, EmptyState, ConfirmDialog, Dimens on a 4 dp base,
  no colour literals in screens, snackbars for feedback).

## Approaches considered

**Muscle detail.** (a) Draw a finer figure but keep 11 groups: cheap, but parts of one group always
light up together, so "more detailed" would be only visual. (b) Finer groups in the data, coarse
areas for filtering: real detail, one migration, filters stay short. (c) Free-form muscle tags:
flexible but no fixed figure to draw. Chosen: (b).

**Rank or goal.** (a) Goals only. (b) Ranks only. (c) Goals first, ranks for the main lifts.
The owner wants goals for sure and ranks if they fit. Chosen: (c).

**Motion.** (a) Shared element transitions between list and detail: striking, but fragile with
type-safe navigation and lazy lists. (b) Plain slide and fade transitions plus targeted
micro-interactions. Chosen: (b).

## Design

### Muscles

New `MuscleGroup` values: CHEST, FRONT_DELTS, SIDE_DELTS, REAR_DELTS, BICEPS, TRICEPS, FOREARMS,
TRAPS, LATS, UPPER_BACK, LOWER_BACK, ABS, OBLIQUES, GLUTES, QUADS, HAMSTRINGS, ADDUCTORS, CALVES,
FULL_BODY, CARDIO, OTHER. Each has an `area` used for filter chips and grouping: Chest, Back
(traps, lats, upper back, lower back), Shoulders (three delts), Arms (biceps, triceps,
forearms), Core (abs, obliques), Legs (glutes, quads, hamstrings, adductors, calves), Full body,
Cardio, Other.

Upgrade mapping for old names, in the migration, in the Room converter and in backup decoding:
BACK to LATS, SHOULDERS to FRONT_DELTS, CORE to ABS. Built-in exercises are then re-tagged from
the seed list (seed version 3), overwriting main and secondary muscles of built-ins only. Custom
exercises keep the mapped values; the user can change them in the editor.

### Body figure

One reusable composable draws front and back on a fixed grid with smooth outlines. Regions:
front shows traps (upper), front and side delts, chest, biceps, forearms, abs, obliques,
adductors, quads, calves; back shows traps, side and rear delts, upper back, lats, lower back,
triceps, forearms, glutes, hamstrings, adductors, calves. Head, neck, hands, knees and feet are
neutral. Fill per muscle comes from a 0..1 intensity; 0 is the untrained surface tone.

Uses:
- Statistics: both views, shaded by sets, tap a muscle to select it; a panel below shows its sets
  in the period and the exercises that trained it. Colours animate when the period changes.
- Exercise list: small single-view thumbnail per row (the view that shows the main muscle), main
  muscle full accent, secondary at half.
- Exercise detail and editor: both views with a legend (Main, Also works).

### Exercises

- Library: search, then a row of filter chips with menus: Area, Equipment, Sort (Name, Recently
  used, Most used). Rows show the thumbnail, name, "Main muscle · Equipment" and, when used, how
  long ago ("3 days ago").
- Picker: the same list and filters.
- Detail: a Muscles card at the top (figure, Main and Also works chips), then the existing
  records, chart and history.
- Editor: main muscle chosen by area (chips grouped under area headings), "Also works" the same,
  live figure preview.

### Goals

Table `goal`: id, kind (WEEKLY_WORKOUTS, LIFT, MEASUREMENT), exerciseId, recordKind,
measurementTypeId, target, startValue, deadline, createdAt, achievedAt, archived.

- Workouts per week: target count; this week's count and the streak of weeks that met it. One at
  a time; adding another replaces it.
- Lift: exercise plus what counts (heaviest weight, estimated 1RM, most reps, longest time,
  offered by exercise type); progress from the best at creation to the target.
- Measurement: any measurement type; direction from start to target (lose or gain).
- Optional deadline: shows days left; past due and not reached shows "Missed" but stays editable.
- Reaching a target sets achievedAt once (checked after a workout is finished and after
  measurements are logged). The workout summary shows goals reached in that workout.

Profile shows a Goals card (up to three active goals with progress bars, "All goals" link) and
the weekly target. Goals screen: active, then reached; add with a FAB; edit or delete per goal.
Workout home shows "2 of 3 workouts this week" when a weekly goal exists.

### Ranks

Lifts: Bench Press, Squat, Deadlift, Overhead Press (barbell). Score = best estimated 1RM ÷ body
weight (latest "Body weight" measurement, kg or lb). Five levels: Beginner, Novice, Intermediate,
Advanced, Elite. Thresholds (ratio to body weight, reaching Novice / Intermediate / Advanced /
Elite):

| Lift | Men | Women |
|------|-----|-------|
| Bench | 0.75 / 1.0 / 1.5 / 2.0 | 0.5 / 0.7 / 0.95 / 1.25 |
| Squat | 1.0 / 1.5 / 2.0 / 2.5 | 0.75 / 1.1 / 1.5 / 1.9 |
| Deadlift | 1.25 / 1.75 / 2.25 / 2.75 | 1.0 / 1.35 / 1.75 / 2.25 |
| Overhead press | 0.5 / 0.7 / 0.9 / 1.15 | 0.35 / 0.5 / 0.65 / 0.85 |

These are rough rule-of-thumb numbers chosen for this app, not taken from any published table.
Standards differ by sex, so the Ranks card asks once which set to use (a setting, changeable).
Without a body weight it asks the user to log one. Ranks screen: per lift the level, the ladder
with each level's weight for the current body weight, and how much is missing to the next.

### Motion

- Navigation: forward slides in from the right with a fade, back reverses it; switching tabs
  cross-fades. 250 to 300 ms, standard easing.
- Set tick: the row tints to the success colour and the check scales with a short spring.
- Lists: items animate placement, appearance and removal (workout exercises, measurements,
  goals, photos).
- Charts: lines and bars draw in once when shown; the body figure fades between periods.
- Workout summary: record and goal cards enter staggered with a small scale.
- Body tab FAB swaps with a scale animation.
- Compose follows Android's animator duration scale, so "Remove animations" turns all of this
  off.

## Left to the builder

Exact polygon shapes, durations within the limits above, copy, icon choices, which lifts show on
the Profile card when fewer than four have data, test coverage.

What the builder decided:

- Durations: screens 280 ms, tabs 200 ms, small state changes 200 ms, chart draw-in 280 ms,
  summary cards 40 ms apart (`ui/theme/Motion.kt`).
- The Profile ranks card always lists all four lifts; a lift without sets says "Not logged".
- Ranks match the built-in exercises by name ("Bench Press (Barbell)", "Squat (Barbell)",
  "Deadlift (Barbell)", "Overhead Press (Barbell)"). Body weight counts in kg, kgs, lb or lbs.
- The standard (men or women) is changed on the Ranks screen. "Enter body weight" logs into the
  "Body weight" measurement, creating it in the user's unit if there is none.
- Goals: a body goal needs one logged value to start from. Weekly goals have no deadline and are
  never "reached"; they show "Done this week" and a streak. Editing a goal keeps its kind and
  subject; changing the target clears "reached". Set volume is not offered as a lift target.
- The workout summary lists goals reached between the workout's start and ten minutes after it
  ended.
