# Ironlog 1.2.0: test, fix, and learn from the best apps

Owner's request: "Test the app, fix bugs, make it better, look at good apps and do what they do."
The owner opted out of small questions, so every choice below is my call.

## What testing found

- **Body list:** the full-width "Add measurements" button sits under the "+" button when the list rests near the screen's end. Fixed: the button keeps its own width, so it never reaches into the "+" button's column (`BodyFabTest`).
- **Clock format:** Health Connect said "12:25 PM" and History said "12:25", whatever the phone was set to. Fixed: every time of day follows the phone's 12 or 24 hour setting through one helper (`ui/components/Clock.kt`, `ClockTest`).
- **Data loss by a mis-tap:** "Remove exercise" and "Delete set" act at once, with no way back.
- **Dead end:** tapping an exercise's name in a workout does nothing. Hevy opens the exercise's history there.

## What the best apps do that Ironlog does not (Hevy, Strong)

Researched in reviews and comparisons. The themes lifters repeat are fast logging, reliability, and seeing progress while training. Picked by value for one lifter who logs every session:

1. **Undo** after removing an exercise or deleting a set: a snackbar with Undo puts back exactly what was removed (same rows and ids, supersets and order included).
2. **Exercise name opens its details** (history, charts, records) from the workout.
3. **Live records:** a ticked set that beats a record gets a trophy at once, and a short message names the record ("New record: heaviest weight"). Hevy's most loved moment.
4. **A light tick:** a short vibration when a set is ticked, like a physical tick.
5. **A "workout running" notification** with the elapsed time and a tap back into the workout, so the workout is one tap away from anywhere, like Hevy's live activity.
6. **Import from Hevy or Strong** (CSV export), with a preview before anything is written, matched by column names, kg or lb, and written in one transaction. The format is from public descriptions, not verified on a real file yet. The owner will be asked for one.

## Non-goals

RPE per set (needs a database change for a field the owner has not asked for), a watch app (dropped by the owner in 1.0.0), cloud sync.

## Approaches

- Undo: re-insert the removed rows with their old ids (chosen), against a "soft delete" column (needs a migration, and every query would have to skip hidden rows).
- Live records: compare a ticked set with the records from earlier workouts, in memory, with the existing `computeRecords` (chosen), against storing records (they are derived data, and storing them would have to be kept in sync on edits).
- Running notification: a plain ongoing notification with a chronometer, posted while a workout is open and removed when it ends (chosen), against a foreground service (Android 14 limits which types are allowed, and nothing has to keep running in the background: the chronometer counts by itself).
