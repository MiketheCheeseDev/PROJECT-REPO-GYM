# Ironlog 0.4.0: design pass

## Intent

The owner asked for a better overall design. They liked the look of 0.2.0 ("Looks really good"),
so this pass makes the existing dark theme with an orange accent feel more deliberate. It does not
replace it. The owner left all design calls to me.

What is wrong today (from the 0.3.0 screenshots):

- Every screen uses the default Roboto at default weights, so the app looks like a Material sample.
- Numbers are the most important content in a gym log (kg, reps, volume, streaks), but they are set
  the same size as labels. `StatItem` even puts the label above the value, although its own comment
  says "value over label".
- Every block is the same 12 dp card on `surfaceContainer`, so nothing stands out.
- The workout home starts with a goal row that only appears when a weekly goal exists. Without one,
  the first screen has no picture of how training is going.

## Goals

- One clear typographic voice: condensed, heavy numerals for the numbers, a calm sans for the rest.
- Numbers lead and labels follow, the same way on every screen.
- The workout home opens with the current week at a glance.
- No new colours in screens. Everything goes through the theme.

## Non-goals

- No new palette and no light-theme redesign beyond what the type change brings.
- No layout rewrite of the active workout (it works, and it is used with sweaty hands).
- No new features besides the week header.

## Anti-goals

- Decoration for its own sake: gradients, glows, extra motion.
- Anything that makes logging a set slower or the set fields smaller.

## Tokens

Colour (kept, already in `Theme.kt`):

| Name | Hex | Role |
|---|---|---|
| Ink | `#0F1115` | page background (`surface`) |
| Plate | `#1A1D23` | cards (`surfaceContainer`) |
| Steel | `#9AA0A8` | labels and secondary text (`onSurfaceVariant`) |
| Chalk | `#E8EAED` | text and numbers (`onSurface`) |
| Orange | `#FF6B2C` | default accent (user can change it) |
| Done green | `#22C17E` | completed sets (`tertiary`) |

Type: Barlow and Barlow Condensed, bundled in the app (SIL Open Font License). Barlow comes from
road and rail signage; the condensed bold reads like the numbers stamped on plates and on a
scoreboard, and it fits big numbers into narrow phone columns.

| Material role | Face | Use |
|---|---|---|
| display, headline | Barlow Condensed Bold, tabular figures | big numbers, hero values |
| titleLarge | Barlow Condensed SemiBold 24 sp | screen titles in the top bar |
| titleMedium, titleSmall | Barlow SemiBold | card titles, section headers |
| body | Barlow Regular | text |
| label | Barlow Medium | buttons, chips, small labels |

All numerals use tabular figures (`tnum`) so columns of weights line up and timers do not jitter.

## Layout

Workout home, top of the list, sitting on the page background with no card around it:

```
Workout                                 <- condensed title
3                 workouts this week    <- display numeral, label beside it
                  goal 4, 2 week streak <- only with a weekly goal
[M] [T] [W] [T] [F] [S] [S]             <- trained days filled with the accent,
                                           today outlined, future days dimmed
Quick start
[ Start empty workout ]
Routines ...
```

`StatItem` everywhere (history, profile, statistics, measurements, active workout):

```
12 450 kg      <- headline numeral, Chalk
Volume         <- body small, Steel
```

Set fields in the active workout use the condensed face at a larger size, same field height.

Each strength rank card leads with two `StatItem`s: the level (in the accent) and the best
estimated 1RM.

Alignment stays left aligned. Cards keep their 12 dp corners; the hero has no card at all, which is
what separates it from the list below.

## Principles

1. Numbers are the hero. Everything else stays quiet.
2. One face family, two widths: condensed for numbers and titles, normal width for reading.
3. The most important block on a screen does not need a box.

## Review against the brief

- A dark screen with one bright accent is a common default look. It stays because the owner chose
  and liked it, and the accent is their setting. The distinct part of this pass is the type.
- Condensed sports type often comes with ALL-CAPS labels. Labels here stay in sentence case.
- I considered Bebas Neue and Oswald. Both are the usual choice for "fitness" and Bebas has no
  lowercase, so titles would shout. Barlow has a full family with a matching text face.

## Decided by me (owner opted out of questions)

- Font family, sizes, the week header and its placement.
- The weekly goal row on the home screen is folded into the week header; the full goal list stays
  on the Profile tab.
- Middle-dot meta strings ("Chest · Barbell") stay: they are short, Material lists use them, and
  changing nine strings adds nothing for the owner.

## Version

0.4.0-beta, version code 9.
