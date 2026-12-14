# Ironlog: body tracking and statistics

## Intent

The owner asked for, in their words: progress photos "you can take and compare later on, on the
device, never on a server"; custom measurements ("for example arm dimensions, this should be
really open for the user"); "a few extra features you can think of"; and statistics like Hevy's,
"a way to see the muscles you trained and more statistics". As before, the owner delegated every
design call ("the design is your choice ... do what you think is right"), so everything below
not quoted is the builder's call.

## Goals

- Progress photos: take with the camera or import from the gallery, browse, filter by pose,
  compare two photos side by side or with a slider.
- Measurements the user defines freely (any name, any unit), logged over time with a chart.
- Statistics: muscles trained (a body figure coloured by sets, plus sets per muscle), period
  totals, top exercises, records set in the period, training calendar.
- Extras (builder's choice): plate calculator, secondary muscles per exercise, workout duration
  chart, CSV export of workouts.

## Non-goals

- Cloud anything, sharing, body-fat estimation from photos, AI.
- Measurement unit conversion: a measurement keeps the unit the user gave it.

## Anti-goals

- A progress photo reaching any server. That includes Android's automatic Google Drive backup,
  which is on for this app (`android:allowBackup="true"`) and would upload app files by default.
- An update that loses or locks the owner's existing workouts (the app is installed with data).

## Constraints

- Database version 1 is on the owner's phone. Version 2 must migrate it (Room auto-migration from
  the exported `1.json`), and a test must prove a v1 database with data opens as v2 intact.
- Backups made by v1 (JSON) must still restore.
- No emulator: screens are checked through the Robolectric screenshot tour.

## Approaches considered

1. **Photos in app-private storage, metadata in Room (chosen).** Files under
   `filesDir/progress_photos`, invisible to other apps and the gallery, excluded from Google
   backup by backup rules; rows in Room so they join the existing backup and migration story.
2. Photos in the shared gallery (MediaStore). Rejected: the gallery syncs to Google Photos on most
   phones, which breaks "never on a server".
3. Photos encrypted at rest. Rejected for now: app-private storage is already sandboxed, and a
   lost key would lose the photos. Can be added later.

For the body figure: drawn in code from simple shapes (own stylised figure), rather than an image
asset or a library, so it scales, follows the theme and copies no one's artwork.

## Design

### Navigation

Five tabs: Workout, History, Exercises, **Body**, Profile. Body has two tabs at the top:
Measurements and Photos. Profile keeps the all-time summary and weekly chart and links to
**Statistics** and **Calendar**.

### Measurements

- Types: name, unit (free text; chips suggest cm, in, mm, kg, lb, %), position. Add from a list
  of suggestions (body weight, body fat, neck, shoulders, chest, left/right arm, left/right
  forearm, waist, hips, left/right thigh, left/right calf; lengths in cm or in depending on the
  weight unit) or as a custom one. Rename, change unit, reorder (move up/down), delete.
- Entries: value, date. "Log" screen enters today's values for all types at once (last value as
  placeholder). Detail screen per type: current, change since first, lowest, highest, line chart,
  history with edit and delete.

### Progress photos

- Camera through the system camera app writing into the app's cache (FileProvider), or picked
  from the gallery (system photo picker). Every photo is re-encoded on import: EXIF rotation
  applied, longest side at most 2048 px, JPEG quality 90, all metadata (GPS included) dropped.
  The gallery original stays where it was; the screen says so.
- Each photo: date (from EXIF for imports, else now; editable), pose (Front, Side, Back or none),
  note. Grid by year (changed from by month while building: photos are usually weeks apart, so
  month rows held one photo each; every thumbnail shows its day), pose filter, compare mode (pick
  two, or long-press a photo). Compare: older is "Before"; side by
  side or a drag slider over the same frame; "N days apart".
- Excluded from Google backup (`dataExtractionRules` for Android 12+, `fullBackupContent` before)
  but allowed in direct device-to-device transfer, which never touches a server. Workout data
  stays in Google backup as a safety net.

### Backup

Export becomes a `.zip`: `backup.json` (format version 2, now with measurements and photo rows)
plus `photos/<file>`. Import takes the zip or an old `.json`. Restore stages photo files first and
replaces everything only after the database restore succeeded. Entries other than `backup.json`
and `photos/<plain file name>` are ignored (no path tricks).

### Statistics

- Period: 7 days, 30 days, 3 months, 1 year, all.
- Totals: workouts, time, volume, sets, reps, average duration.
- Muscles: completed working sets (warm-ups excluded) count 1 for the primary muscle and 0.5 for
  each secondary muscle. A front and back figure colours each muscle from the surface colour to
  the accent by its share of the busiest muscle; below it, bars of sets per muscle. Full body,
  cardio and other only appear in the bars.
- Top exercises by sets; records set in the period (same rules as workout summaries: the first
  session of an exercise sets none).
- Calendar: month grid, workout days marked, month list of workouts.

### Extras

- Secondary muscles on exercises (new column), filled in for the built-in exercises, including on
  existing installs (once, only where still empty), editable for every exercise.
- Plate calculator: from the exercise menu in a workout; bar weight and available plates in
  Settings per unit (kg defaults 20 kg bar, 25/20/15/10/5/2.5/1.25; lb defaults 45 lb bar,
  45/35/25/10/5/2.5). Greedy per side; if the weight cannot be made exactly, shows the closest
  lower weight and the difference.
- Profile chart gets a Duration option.
- Settings: "Export workouts as CSV" (finished workouts, completed sets, weight in the chosen unit).

## Build order

1. Data: entities, converters, DAO, auto-migration 1 to 2 with a migration test, repositories,
   photo store, backup v2 with tests, seed secondary muscles.
2. Domain: muscle sets, period summary, top exercises, record events, plates, with tests.
3. UI: navigation, Body (measurements, photos, compare), Statistics, Calendar, plate calculator,
   exercise editor secondary muscles, Settings additions, Profile changes.
4. Screenshot tour over every new screen, review, release build.
