# Ironlog 1.1.0: widgets and a better body figure

Status: approved by the owner's request ("make a plan right now"); small questions are the builder's call.

## Intent

The owner uses a Xiaomi 14T every day (HyperOS 2 on Android 15; 6.67 inch AMOLED, 1220 x 2712 px,
about 446 ppi, 144 Hz). They want:

1. More home screen widgets, more ways to set each one up, and a clean look on that phone.
2. A body figure that looks like a body: more detailed, better proportions, a more modern look.

"Make the design a bit more modern" is read as the figure and the widgets, not a redesign of the
whole app (the app had its design pass in 0.4.0). Builder's call; the owner can widen it.

## Goals

- Five widgets that share one look and one set of common options, each with its own options.
- Every widget looks right at the sizes the 14T's launcher gives and with the phone's text size.
- Widgets stay correct on HyperOS, which stops background work of apps it does not trust.
- A new figure: continuous silhouette, real proportions, muscles split into their visible parts,
  thin gaps between muscles, flat modern fills. Tapping a muscle still selects it.
- The same figure drawn into a widget.

## Non-goals

- New muscle groups or any database change (`MuscleGroup` stays as it is; database stays version 7).
- Lock screen widgets, Wear OS, a redesign of the other screens.
- Widget options in backups (they belong to one placed widget on one phone).

## Anti-goals

- A widget that shows old data as if it were current (a day strip stuck on yesterday).
- A figure that is busier but harder to read when small (the exercise list draws it at about 56 dp).
- An option that does nothing on the owner's phone.

## Approaches

**Figure.** (a) Redraw the polygons with the current technique: cheap, but polygons with rounded
corners are why the muscles look like beans today. (b) Store every shape as SVG path data (lines
and curves) and add a small parser whose output feeds Compose drawing, Android canvas drawing for
widgets, and tap testing: one source for three uses. (c) Vector drawable files per muscle: hard to
tap test and to tint per muscle from code. **Picked (b).**

**Widgets.** (a) One widget with many modes: one entry in the launcher, but each mode compromises
its layout. (b) Several focused widgets sharing a frame, a style and an options screen. (c) Plain
RemoteViews without Glance: more control, but the app already uses Glance 1.2.0 and its tests.
**Picked (b) on Glance.**

## The figure

- Grid stays 100 x 220 per view, so every caller keeps its size. Proportions: about 7.5 heads tall,
  shoulders about 2 heads wide, hips a little narrower than shoulders, arms hanging slightly away
  from the body with hands, legs with knees and feet.
- A base silhouette (head, neck, torso, arms, hands, legs, feet) is one path in
  `surfaceContainerHigh`. Muscles lie on top as shapes that tile the muscle areas, with a 0.8 grid
  unit gap in the card colour between them (an anatomy chart look, no outlines).
- Parts per view. Front: chest (upper and lower part, each side), front delts, side delts, biceps
  (long and short head), forearms (flexors, brachioradialis), abs (six segments plus lower abs),
  obliques (upper and lower), quads (outer, middle, inner), adductors, calves (inner head seen from
  the front), plus neutral neck, serratus, hands, knees, shins, feet. Back: traps (upper and middle),
  rear delts, side delts, triceps (long and lateral head), forearms, lats, upper back (rhomboids and
  teres), lower back (two erector columns), glutes (max and medius), hamstrings (outer and inner),
  calves (two heads plus soleus), adductors (inner thigh), plus neutral neck, hands, feet.
- Fills: intensity as today (`figureShade`, five steps of the accent). Untrained muscles in
  `surfaceContainerHighest`. Selected muscle: a 2 dp outline in the accent and every other muscle at
  60 % opacity. No gradients, glows or shadows.
- Small sizes: below 120 dp tall, parts of the same muscle are drawn without gaps between them and
  neutral parts merge into the silhouette, so the figure stays readable.
- Taps: test against the flattened paths; a tap within 4 grid units of a muscle picks the nearest;
  neutral parts pick nothing.
- Public API stays: `BodyFigure(...)`, `muscleAt`, `preferredView`, `FigureMuscles`, `figureShade`,
  `IntensityLegend`. New: a bitmap renderer for widgets.

## Widgets

Common to all:

- Frame: the launcher's corner radius on Android 12 and later (`system_app_widget_background_radius`),
  24 dp before; 16 dp padding; Glance Material 3 type sizes; buttons are rounded pills in sentence
  case (no upper case).
- Common options, per placed widget: Theme (Like the app, Light, Dark, Wallpaper colours on
  Android 12 and later), Background (Solid, 80 %, 60 %; never clearer, so text stays readable),
  Accent (App accent, Wallpaper on Android 12 and later).
- Options are set when the widget is placed (a configuration screen; on Android 12 and later the
  screen is optional and can be opened again by long press where the launcher offers it), and from
  Settings > Home screen widgets, which lists placed widgets with "Edit". Stored in Glance's state
  for that widget, so removing the widget removes them.

The five widgets (target size in cells; all resizable):

1. **This week** (4 x 2): count or "3 of 4", day strip, bottom row. Options: bottom row (Next
   routine, Quick start, Nothing), show the streak of weeks that met the goal.
2. **Start** (2 x 1, from 1 x 1 to 2 x 2): one tap starts the chosen routine, or opens the running
   workout ("Running since 18:05"). Options: routine (Next in order, a chosen routine, Empty workout).
3. **Muscles** (2 x 2, up to 4 x 2): the figure as a heat map of the period; both views side by
   side when wide, the more trained view when narrow; at 4 x 2 the three most trained muscles as
   text. Options: period (7 days, 30 days), views (Both, Front, Back). Tap opens Statistics.
4. **Last workout** (4 x 2, down to 2 x 2): name, date, duration, sets, volume, new records. Tap
   opens that workout. No own options.
5. **Measurement** (2 x 2, from 2 x 1 to 4 x 2): latest value of a chosen measurement (default body
   weight; custom measurements too), change over the period, a small line chart. Options:
   measurement, period (30 days, 90 days). Tap opens that measurement.

When a chosen routine or measurement no longer exists, the widget falls back (next routine, body
weight) and its options screen says so.

## Xiaomi 14T and HyperOS

- Layouts use Glance's responsive sizes, with breakpoints covering 4 and 5 column home screens on
  screens 393 to 443 dp wide (the 14T's width in dp depends on its display size setting). Widget
  pictures are tested at those sizes and at font scale 1.3.
- HyperOS stops apps without Autostart from running in the background, which can stop the hourly
  update (the day strip would keep yesterday). So: every widget is also redrawn when the app opens;
  and on Xiaomi, Redmi and POCO phones, Settings > Home screen widgets shows a short note with "Open
  app settings" to allow Autostart and set battery use to "No restrictions".
- Settings > Home screen widgets offers "Add to home screen" per widget (`requestPinAppWidget`) where
  the launcher supports it; otherwise it says where to find them (long press the home screen,
  Widgets, Ironlog).

## Release

1.1.0, version code 15. No database change. README: widgets, options, the Xiaomi note, the new figure.

## Left to the builder

The exact path data of the figure (iterate on rendered pictures until it reads as a body at 56 dp
and at full width), breakpoint sizes, the sparkline drawing, the wording of option labels within the
copy rules (sentence case, no dashes).
