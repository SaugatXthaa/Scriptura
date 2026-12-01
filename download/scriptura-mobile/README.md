# ScripturaTuna — temporary mobile web app

A single-file mobile app (Songs · Tune · Chords · Metronome) for checking the
full flow on a phone before the Base44 app is updated. **Everything is inline**
in `index.html` — one file, no build step, no dependencies except Google
Fonts (works fine offline too).

## Deploy on Render (2 minutes)

### Option A — Blueprint (recommended)
1. Push this folder to a Git repo (it contains `render.yaml`).
2. In Render: **New → Blueprint**, pick the repo, **Apply**.
3. Done — Render serves it as a static site on https.

### Option B — Static site
1. In Render: **New → Static Site**.
2. Connect the repo (or drag-and-drop the folder with the CLI).
3. Build command: *(leave empty)* · Publish directory: `.` (this folder)
4. Open the https URL Render gives you.

> The tuner needs the microphone, which browsers only allow on **https** (or
> localhost). Render serves https automatically, so the tuner works as soon as
> it is deployed. Chords / metronome audio work everywhere.

## Remove it later

Just delete the Render service (or the repo) — nothing else depends on it.

## What's inside

- **Songs** — 5 bhajans, Nepali + romanized, chords anchored word-by-word
  (the two-line "chords above lyrics" sheet format is decoded and merged),
  transpose, font size, auto-scroll, chords on/off.
- **Tune** — instrument chooser ("Select tuning" → All instruments), real
  concert pitches: Guitar 6/7/12-string, Bass 4/5-string, Ukulele (+ baritone),
  Violin, Cello, Mandolin, Banjo, Chromatic. Every instrument draws its own
  SVG headstock with tuning pegs you can tap to hear reference pitches.
- **Chords** — GuitarTuna-style library (14 types × 12 roots × 4 instruments +
  progressions), tone-colored dots, ♭/♯ names.
- **Metronome** — circular drag dial (30–240 BPM), tap tempo, beat dots,
  time-signature pill.
