# Ironlog

A personal workout tracker for Android, in the spirit of Hevy, with no paywall and nothing locked.
Kotlin, Jetpack Compose, Room. Everything stays on the phone, except the questions you choose to send
to the optional AI coach; backups are a zip file you export.

What it does: routines, fast set logging with "previous" values, warm-up/drop/failure sets, a rest
timer with notification, history, personal records (heaviest weight, estimated 1RM, best set
volume, most reps), progress charts per exercise, weekly stats, kg or lb, light/dark theme and
accent colors.

Body and statistics: progress photos that never leave the phone (not even in Android's Google
backup) with side-by-side and slider comparison, measurements with any name and unit, a statistics
screen with a muscle map, sets per muscle, top exercises and records per period, a training
calendar, a plate calculator, and CSV export of all sets.

Muscles, goals and ranks: 21 muscle groups (front, side and rear delts, traps, lats, upper and
lower back, abs, obliques and more) on a detailed front and back body figure. Statistics let you tap
a muscle to see what trained it, and every exercise shows its main and secondary muscles. Goals for
workouts per week (with a streak), a lift record or a body measurement, with an optional deadline.
Strength ranks from Beginner to Elite for bench, squat, deadlift and overhead press, by best
estimated 1RM against body weight. Screens, set ticks, lists and charts are animated.

Look: a dark theme with your accent color, set in Barlow and Barlow Condensed. Numbers lead
everywhere (weights, volume, times, ranks), and the workout home opens with this week's workouts and
a strip of the days you trained.

Targets and coach: during a workout every lift shows a target for today (add weight, match your
last session, beat your best by a rep, or a 10% deload after a stall), worked out on the phone from
your last three sessions, and "Fill sets" puts it into the empty sets. The Coach screen (Profile >
Coach) answers questions like "How much progress did I make?" or "Which lift is stuck?" with
Google's Gemini, using your own API key. "Build me a routine" asks it for routines ("4 days,
upper/lower, 60 minutes, dumbbells only"): each one comes back as a card with its exercises, sets,
reps, weights and supersets, built only from exercises in your library, and "Save routine" adds it
at the end of your routines.

Supersets: in a routine or a workout, "Superset with next" in an exercise's menu groups it with the
one below (any number in a row). Grouped exercises carry a "Superset A" label and an accent bar, and
the rest timer starts only after a set of the last exercise in the group. Groups carry over from
routines to workouts and back, and show in history and the CSV export.

While training: a set that beats a record gets a trophy the moment you tick it, and a short message
names the record ("New record: heaviest weight"). Ticking a set gives a light vibration. Removing an
exercise or deleting a set shows Undo, which puts back exactly what was there, supersets included.
Tapping an exercise's name opens its history, charts and records. While a workout runs, a quiet
notification shows its name and time and leads back to it.

Coming from Hevy or Strong: Settings > Import from Hevy or Strong reads their CSV export (Hevy:
Settings > Export & Import Data; Strong: Settings > Export data). It shows what it found before
writing anything, matches exercises by name, adds the ones it does not know with the muscle Other,
and skips workouts that are already in the app, so importing the same file twice is harmless.

Home screen widgets: five of them, under Ironlog in the launcher's widget list, or added from
Settings > Home screen widgets.

- **This week**: this week's workouts (or "2 of 4" with a weekly goal), a dot for each day you
  trained, and one button: Start the routine that comes after your last one, Open the workout that
  is running, or Quick start. Options: what the bottom row offers (next routine, quick start,
  nothing) and the goal streak.
- **Start**: one tap starts a workout, as small as one cell. Options: the next routine in order, an
  empty workout, or a routine you pick. While a workout runs it shows since when and opens it.
- **Last workout**: name, day, time, volume, sets and new records of your last workout; a tap opens
  it.
- **Muscles**: the body figure as a heat map of the last 7 or 30 days, front, back or both, with the
  most trained muscles beside it when there is room; a tap opens Statistics.
- **Measurement**: body weight or any measurement, its change over 30 or 90 days and a line of the
  values; a tap opens it.

Every widget has the same look options: theme (like the app, light, dark, or wallpaper colours on
Android 12 and newer), background (solid, 80 % or 60 %) and accent (the app's or the wallpaper's).
Change them later under Settings > Home screen widgets (Edit), or from a placed widget's own
settings where the launcher offers them. Widgets update when a workout starts or ends and when you
log a measurement. Their layouts are checked at the sizes of a Xiaomi 14T's home screen grid (4 and
5 columns) at normal and large font.

Xiaomi, Redmi and POCO phones stop apps in the background, which leaves widgets showing old numbers.
In the app's system settings allow Autostart and set battery saver to "No restrictions". On those
phones Settings > Home screen widgets shows this note with a button that opens the page.

The body figure (statistics, exercises, the Muscles widget) is drawn from one set of shapes: a
continuous silhouette with real proportions, muscles split into their visible parts with thin gaps
between them, and flat fills in five steps of your accent. Below about 120 dp it merges the parts so
it stays readable.

Health Connect: Settings > Health Connect sends your finished workouts and the body weights you log
to Health Connect, and brings back weight and body fat from other apps, such as a smart scale's. It
is off until you switch it on, and works with whatever you allow (see below).

The designs and the decisions behind them are in
[docs/superpowers/specs/2026-12-14-ironlog-design.md](docs/superpowers/specs/2026-12-14-ironlog-design.md),
[docs/superpowers/specs/2026-12-14-body-and-stats-design.md](docs/superpowers/specs/2026-12-14-body-and-stats-design.md),
[docs/superpowers/specs/2026-12-14-muscles-goals-motion-design.md](docs/superpowers/specs/2026-12-14-muscles-goals-motion-design.md),
[docs/superpowers/specs/2026-12-15-design-pass-design.md](docs/superpowers/specs/2026-12-15-design-pass-design.md),
[docs/superpowers/specs/2026-12-15-coach-design.md](docs/superpowers/specs/2026-12-15-coach-design.md),
[docs/superpowers/specs/2026-12-17-ironlog-1-0-design.md](docs/superpowers/specs/2026-12-17-ironlog-1-0-design.md) and
[docs/superpowers/specs/2026-12-17-ironlog-1-1-design.md](docs/superpowers/specs/2026-12-17-ironlog-1-1-design.md).

## Coach and privacy

The coach is off until you add a key, and nothing is sent until you ask a question. The first
question asks you once to agree before anything leaves the phone.

- **What is sent:** your question, the last 20 messages of the conversation, short instructions for
  the coach, and a text summary of your training (mostly the last 12 weeks: workouts per week, your
  main lifts and records, muscles trained, measurements, goals, ranks, routine names and notes).
  Coach > menu > "What gets sent" shows the exact summary. A routine request also sends the names
  of the exercises in your library, so the coach can only pick from those. Progress photos are
  never sent.
- **To whom:** Google, through the Gemini API, with your own key. Nothing goes to any other server.
- **Free keys:** on Google's free tier, Google may use what you send to improve its products. On a
  paid (billing enabled) key it does not. Pick the key accordingly.
- **Getting a key:** sign in at [aistudio.google.com](https://aistudio.google.com), choose "Get API
  key", create one, then paste it in Settings > Coach > Gemini API key (or "Add API key" on the
  Coach screen). A Google AI Pro subscription does not include an API key by itself; it may come
  with monthly Gemini API credits that a key from AI Studio can use.
- **How the key is stored:** encrypted with a key from the Android Keystore, on this phone only. It
  is not in backups you export, not in Android's cloud backup and not moved to a new phone, so add
  it again there. Settings > Coach shows the questions and tokens used this month.
- **When something goes wrong:** no connection, an answer that takes too long, a key the phone
  cannot store and a model list that fails each say what happened and offer to try again. A
  question without an answer stays, and Retry sends it again (a routine request stays a routine
  request). TalkBack reads each message with who wrote it.

The conversation is stored on the phone and "Start over" deletes it. It is not part of exported
backups.

## Health Connect and privacy

Health Connect is Android's store for health data, on the phone itself. It is built into Android 14
and newer; on Android 9 to 13 it is an app from the Play Store, and Settings offers the link.

- **Off until you switch it on.** Switching it on opens Health Connect's own permission screen.
  Ironlog asks to send workouts, send weight, read weight and read body fat; whatever you allow
  works, and Settings shows what is not allowed with "Allow more".
- **What goes in:** each finished workout as a strength training session (its name, start, end, and
  a line per exercise with its sets and best set), and each body weight you log in Ironlog. A
  workout that is still running is never sent.
- **What comes back:** weight and body fat that other apps wrote, from about a month before you
  first switched sync on (Health Connect lets an app read other apps' data only that far back).
  They land in your "Body weight" and "Body fat" measurements (created if missing), marked as
  imported, so they are never sent back. What Ironlog wrote itself is skipped.
- **When:** when you open the app and the last sync is more than 15 minutes old, a few seconds after
  you finish a workout or log a weight while the app is open, and on "Sync now". Never in the
  background.
- **Changes and deletes:** a workout or weight you delete in Ironlog is removed from Health Connect
  at the next sync, and an edited weight is updated. Every record carries Ironlog's id for it, so
  sending again never makes a duplicate. Turning sync off leaves what is already in Health Connect;
  Health Connect's own settings can delete it.
- **Where it goes:** nowhere else. Ironlog sends nothing to a server for this; other apps see the
  data only if you allow them in Health Connect. What Ironlog remembers about the sync (what it sent,
  the last sync) is not in exported backups or Android's cloud backup.

## Install on your phone

1. Open the newest release on GitHub (Releases on the right of the repo page) on your phone and
   download the `.apk`.
2. Open it. Android asks once to allow installs from your browser or file app; allow it.
3. Later versions install the same way, over the old one, and keep all your data.

An update only installs over the old app if both are signed with the same key. Keep the keystore
file and its password somewhere safe (a password manager is ideal). If the key is lost, export a
backup in Settings, uninstall, install the new build and import the backup.

## Builds and releases

Every push runs the tests and builds an APK, downloadable from the run on the Actions tab
(`.github/workflows/build.yml`). Nothing is published by a push.

You decide the releases. Once, add two repository secrets
(Settings > Secrets and variables > Actions > New repository secret):

| Secret | Value |
| --- | --- |
| `IRONLOG_KEYSTORE_BASE64` | the keystore file, base64 encoded (`base64 -w0 ironlog-release.keystore`) |
| `IRONLOG_KEYSTORE_PASSWORD` | the keystore password (store and key use the same one) |

The keystore must never be committed: this repo is public.

Then, for each release:

1. Releases > Draft a new release.
2. Tag: type the version with a `v`, for example `v0.1.0-beta`, and pick "Create new tag on publish".
3. Title, for example `Beta 0.1.0`. Tick "Set as a pre-release" for a beta.
4. Publish. A few minutes later the APK (`ironlog-0.1.0-beta.apk`) appears under Assets.

The tag without its `v` becomes the version shown in Settings. The version code is the build's run
number, so every release installs over the previous one.

## Build it yourself

Needs JDK 17 or newer and the Android SDK (`sdk.dir` in `local.properties`).

```bash
./gradlew assembleDebug
```

The debug build installs as "Ironlog Debug" next to the real app, so trying a change never touches
your real data. A release build signed with your key:

```bash
IRONLOG_KEYSTORE_FILE=/path/to/ironlog-release.keystore IRONLOG_KEYSTORE_PASSWORD=... ./gradlew assembleRelease
```

## Tests

```bash
./gradlew testDebugUnitTest
```

Unit tests cover the calculations, records, stats, goals, ranks, the database migrations, the
Health Connect sync (against a Health Connect in memory), the coach's routines (against a canned
Gemini answer), the widgets' data and layouts at each size, and the workout flow against a real
Room database (Robolectric). A screenshot tour taps through every screen with sample data and writes
PNGs to `app/build/screenshots`: the app's screens, every widget (`WidgetPictureTest`, including
`14t-*` pictures at the Xiaomi 14T grid sizes at font scale 1.0 and 1.3), the body figure
(`BodyAtlasPicture`) and the widget options screen (`WidgetOptionsScreen`):

```bash
./gradlew testDebugUnitTest -Pscreenshots --tests '*ScreenshotTour*' --tests '*WidgetPictureTest*' --tests '*BodyAtlasPicture*' --tests '*WidgetOptionsScreen*' --tests '*CoachDialogsTest*' --tests '*PlateCalculatorDialogTest*'
```

## Customizing

- Built-in exercises: `app/src/main/java/com/ironlog/app/data/SeedExercises.kt` (seeded only into
  an empty database, so on an existing install add new ones in the app instead)
- Colors, spacing, type: `app/src/main/java/com/ironlog/app/ui/theme/Theme.kt`. The fonts are in
  `app/src/main/res/font` (Barlow by The Barlow Project Authors, SIL Open Font License 1.1, see
  [docs/FONT-LICENSE-Barlow.txt](docs/FONT-LICENSE-Barlow.txt))
- Accent colors offered in Settings: `Accent` in `app/src/main/java/com/ironlog/app/data/model/Enums.kt`
- Default settings: `app/src/main/java/com/ironlog/app/data/settings/SettingsRepository.kt`

A change to the database schema (`data/db/Entities.kt`) needs a Room migration and a higher
database version, or the updated app refuses to open the old database and crashes on start. Room
writes each schema to `app/schemas`, which is what a migration is checked against. Export a backup
before trying one.
