# Ironlog 0.5.0: progression targets and an AI coach

## Intent

The owner wants something like Hevy's trainer: advice on what to train and on progressive overload.
They will not use it daily. The main use is asking, in plain words, questions the statistics screen
cannot answer by itself: "how much progress did I make, relative to what?". The repository is
public, so other people could install the app; anything that sends data out has to say so first.

The owner agreed to this design (two parts, below) and chose Google's Gemini API, because they have
Google AI Pro. Sending a training summary to the API is fine with them.

## Goals

- While training, every lift shows a target for today, computed on the phone, free and offline.
- A Coach screen where you ask questions about your training and get answers that use your real
  numbers.
- Each user brings their own Gemini API key. Nothing works, and nothing is sent, without one.
- Clear disclosure before the first request: what is sent, to whom, and the free-tier caveat.

## Non-goals

- No server of our own, no accounts, no analytics.
- The coach does not change routines or data. It only answers.
- No streaming answers, voice or images in this version.
- No other AI providers in this version (the client sits behind one small interface, so Claude or
  another provider can be added later).

## Anti-goals

- Sending anything without the user asking (no background calls, no automatic weekly review).
- Sending progress photos, ever.
- The API key ending up in the repository, the APK, logs, the backup zip or Android cloud backup.
- Targets that nag: they are a hint above the sets, never a blocker.

## Facts this design rests on (checked December 2026)

- Google AI Pro does not include an API key. It gives monthly Gemini API credits that apply to a
  paid key created in Google AI Studio. A free key with no billing also works, with rate limits.
- On the free tier, Google marks content as "used to improve our products"; on the paid tier it
  does not. This goes into the disclosure text.
- REST: `POST https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`,
  key in the `x-goog-api-key` header, body with `systemInstruction`, `contents` (roles `user` and
  `model`, `parts[].text`) and `generationConfig.maxOutputTokens`. Answer text in
  `candidates[0].content.parts[].text`; `finishReason`, `promptFeedback.blockReason` and
  `usageMetadata` (`promptTokenCount`, `candidatesTokenCount`, `thoughtsTokenCount`,
  `totalTokenCount`). `GET /v1beta/models` lists models with `supportedGenerationMethods`.
- Model names change often (Gemini 3.x and 4 are current). The app therefore lists the models the
  key can use and lets the user pick; the default is `gemini-3.8-flash`, a stable model with a free
  tier.

## Approaches considered

1. **Rules on the phone only.** Free and private, but cannot answer open questions like "how much
   progress did I make".
2. **AI for everything, including the per-set targets.** A network call every time a workout
   starts, slow and paid for something a rule does well.
3. **Both: rules for targets, AI for questions (chosen).** Each part does what it is good at. The
   owner agreed to this.

For the AI part: Google's Android SDKs now go through Firebase, which needs a Firebase project
and a config file in the repository. A small REST client on `HttpURLConnection` with
kotlinx.serialization (already in the project) needs no new dependency and is easy to test with a
fake transport. Chosen.

## Part A: progression targets

What the user sees, in a running workout, under each exercise's name (weight-and-reps and reps-only
exercises):

```
Bench Press (Barbell)                       ⋮
Target  82.5 kg × 8        (tap: why, and "Fill sets")
SET  PREVIOUS   KG   REPS  ✓
```

Rules, from the last three sessions of that exercise (working sets only: done, not warm-up):

1. No earlier session: no target.
2. Stalled: the last three sessions used the same top weight and the total reps at that weight did
   not go up from the oldest to the newest, and the newest session dropped reps across its sets.
   Target: about 10% less, rounded down to the weight step, reps of the first set. Reason: "Stuck
   for 3 sessions. Drop the weight and build back up."
3. Every set at the top weight reached the reps of the first set (no drop-off). Target: top weight
   plus one step, same reps. Reason: "All sets hit 8 reps last time."
4. Otherwise (reps dropped off): same weight, the first set's reps on every set. Reason: "Match 8
   reps on every set, then add weight."
5. Reps-only exercises: best set's reps plus one.

Weight step: 2.5 kg (2 kg for dumbbells and kettlebells), 5 lb in pounds. Targets are computed in
the user's unit and stored in kg like all weights.

Tapping the target opens a small dialog with the reason and a "Fill sets" button. It writes the
target into every set of that exercise that is not done and has no weight yet. A setting in
Settings > Workout, "Show targets", turns the row off (default on).

## Part B: the coach

### Where it lives

Profile tab, a third row under Statistics and Calendar: "Coach, ask about your training". No new
bottom tab: it is not a daily screen.

### Coach screen

```
Coach                                   ⋮  (What gets sent, Start over)
┌──────────────────────────────────────┐
│ coach: You trained 14 times in the    │
│ last 6 weeks...                       │
│                    you: Is my bench   │
│                    still improving?   │
└──────────────────────────────────────┘
[How much progress did I make?] [Review my last week] [What should I train next?] [Which lift is stuck?]
[ Ask about your training...         ] (send)
```

- Without a key: a card explaining the coach, what it sends, and a button to Settings.
- First send ever: a consent dialog. "Your question and a summary of your training go to Google's
  Gemini API. On a free API key Google may use them to improve its products. Progress photos are
  never sent." Buttons "Send" and "Cancel". Accepting is stored; it is not asked again.
- Suggestion chips fill and send a question.
- While waiting: a "Thinking..." bubble. Errors show under the last question with "Retry": no
  connection, invalid key, rate limit reached, answer blocked, other.
- "What gets sent" shows the exact summary text the next request would include.
- "Start over" clears the conversation (confirm dialog).
- Answers are plain text. The prompt asks for short paragraphs and "- " bullets; the screen shows
  bullets as an indented list and strips stray `**`.

### Settings > Coach

- API key: a field showing "Saved" or empty, "Save" and "Remove". A line on where to get a key.
- Model: a dropdown filled by "Check key" (lists the key's models that support `generateContent`);
  without a check it shows the saved model, default `gemini-3.8-flash`.
- Usage this month: questions asked and tokens used. No money figure: the price depends on the
  model and the tier.
- The disclosure text again.

### What is sent

Each request rebuilds the summary from the database, so it is always current, and sends the last
20 messages of the conversation. The summary is plain text, at most about 12,000 characters:

- Today's date, weight unit, latest body weight and measurements with their 12-week change.
- All-time workouts and week streak; workouts and volume per week for the last 12 weeks.
- For up to 15 exercises trained most in the last 12 weeks: sessions, the last three sessions' top
  sets, best estimated 1RM now and 12 weeks ago.
- Records set in the last 12 weeks.
- Working sets per muscle group, per week, for the last 4 weeks.
- Goals with progress, strength ranks, routines with their exercises.
- Workout and exercise notes from the last 12 weeks.

Never sent: photos, the backup, anything about other apps.

### Instructions to the model

A fixed system text: a strength coach inside a workout log; use the numbers in the summary and name
them; say when the data is too thin; keep answers short; plain text with "- " bullets; the user's
unit; no medical diagnosis, suggest a professional for pain. The summary follows the instructions in
the same system instruction.

### Keeping the key safe

- Stored encrypted with an AES key from the Android Keystore, in its own preferences file.
- That file is excluded from Android cloud backup and device transfer, and from the backup zip.
- Never logged, never shown again after saving.
- `INTERNET` permission is added; it is the app's first network use. The README gets a Privacy
  section describing exactly this.

### Stored on the phone

A new Room table `coach_message` (id, role, text, createdAt, inputTokens, outputTokens), database
version 4 with a migration. Not part of the backup zip: the conversation is disposable.

## Left to the builder

Exact copy beyond the strings above, the chat bubble styling within the 0.4.0 design (Barlow,
colours from the theme), error message wording, and the summary's exact line format.

## Version

0.5.0-beta, version code 10.
