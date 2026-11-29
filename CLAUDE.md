# CLAUDE.md

Piano sight-reading trainer: a browser app that generates endless random sheet music and advances as the learner plays, using an on-screen keyboard or a real piano over Web MIDI. This is a **training project**; keep it small and avoid over-engineering. Keep to piano practice with a MIDI piano: no rhythm scoring, MusicXML, social features or native apps.

## Stack

- **Scala 3.9.0**, **sbt 1.13.1**, **JDK 25**. These pins date from when the project had a backend; they are kept as they are, and relaxing them is possible later.
- **One module, no backend**: **Scala.js** (1.23) + **Laminar** for the UI, `scalajs-dom` for browser APIs. Notation rendering uses VexFlow behind a typed facade in the `notation` package (vendored UMD bundle loaded by a script tag, no npm). Web Audio is used for key sound; Web MIDI goes through a minimal private facade in `input/WebMidi.scala`, since scalajs-dom 2.8.1 has no MIDI types. Persistence is `localStorage` only.
- **Tests**: munit, running on Scala.js/Node (needs Node via `nvm use`).
- **Toolchain pins:** `.sdkmanrc` (Temurin JDK 25 + sbt 1.13.1, apply with `sdk env`) and `.nvmrc` (Node 26, apply with `nvm use`; needed to run tests). In a fresh shell run `sdk env` and `nvm use` before sbt, otherwise the default JDK may be used.
- **Local server:** `docker-compose.yml` serves `dist/` with `nginx:1.28-alpine` on port 8080 (`sbt dist && docker compose up -d`); `jwebserver -d "$PWD/dist" -p 8080` also works. MIDI needs localhost or HTTPS.
- **Style:** braces only, no indentation syntax, in every file.

## Modules

| sbt project | Dir | Role |
|---|---|---|
| `frontend` | `frontend/` | The whole app. `Main` mounts `ui.App` into `#app`. `input.NoteInput` is the abstraction virtual keyboard and MIDI implement. Package `sightreading.shared` holds pure logic (`Hand`, `InputMode`, `PracticeSettings`, `Step`, `NoteGenerator`, `Score`, ...): no DOM, no Scala.js APIs, so its tests stay fast. |
| `root` | `.` | Aggregates `frontend`; `sbt compile`, `sbt test`, `sbt dist` run on it. |

## How the pieces connect

- `sbt dist` (task `dist` in `frontend`, alias in the root) links with `fastLinkJS` and assembles `dist/`: `index.html` and `vexflow.js` from `frontend/src/main/static/`, plus `main.js` and `main.js.map`. All references are relative, so any static server works. `dist/` is git-ignored. This uses **fastLinkJS only**; production would need `fullLinkJS`.
- `practice.html` loads the same `main.js` with `data-page="practice"` on `#app`; `Main` then mounts `ui.PracticeApp` (falling notes from a MIDI file, wait mode, MIDI piano only) instead of `ui.App`. Each track is `Practice` (the song waits for the learner), `Auto` (plays itself through `Synth`) or `Hidden`. The song loops over a bar.beat range (`LoopRange`, edited in fields or by dragging `ui.TimelineStrip`). Pure parts are `shared.MidiFile` (reader; ignores the file's tempo changes, keeps the first time signature), `shared.Practice` (wait-mode engine), `shared.AutoPlay` and `shared.Bars`; `ui.PracticeCanvas` draws lane and 88 keys on one canvas. `system.ScreenWakeLock` holds a screen wake lock while keys are played (`shared.WakeLockPolicy`: released after a minute without keys).
- The practice page's settings live in the URL (`shared.SessionParams`: `bpm`, `zoom`, `from`/`to` as bar.beat, `tracks` as p/a/h per track, `fx`, `level` for effect strength, `start=wait` for the loop start, `easy=1`; only non-defaults are written, invalid values fall back); the page rewrites the query with `replaceState`, and "Reset to defaults" clears it. Notes on black keys are drawn in a darker tone with a light outline.
- Effects on the practice page: `shared.EffectTheme` (Plain, Neon, Sparks, Flames, Fireworks, Ripple, Lightning, Confetti; Plain by default under reduced motion) scaled by `EffectIntensity` and `shared.ParticleSystem` (pure simulation, tested); `ui.EffectLayer` draws the particles additively (flashes over everything, the tall ones beneath the notes so they never hide them) and `ui.PracticeCanvas` the glow, beams and key tints. Every hit, played by the learner or by an auto-play track, emits a strike at its key. `shared.Repeats` finds fast repeats of one pitch: they alternate in tone and get a `×N` badge.
- `gallery.html` (`data-page="gallery"`, `ui.GalleryApp`) lists a songs folder chosen with the File System Access API (Chrome/Edge): `Name.mid` is the title, `Name.jpg|png|webp` the cover (`shared.LibraryScan`). `library.Library` keeps the folder handle in IndexedDB; a card opens `practice.html?song=Name.mid`, which reads the file through the same handle. A song without a cover (or whose image will not load) gets `shared.DefaultCover`, a generated SVG tinted from the title.
- There is no server, no JSON API and no database. Nothing crosses a wire; settings and records go in `localStorage`.
- Both-hands behaviour depends on `InputMode`: MIDI can play both notes at once, the virtual keyboard must play them one after another.

## Commands

Run all of these on JDK 25 (after `sdk env` and `nvm use`).

```sh
sbt compile                          # compile
sbt test                             # unit tests (Scala.js on Node)
sbt dist                             # build the static site into dist/
sbt frontend/fastLinkJS              # link the JS bundle only
sbt dist && docker compose up -d     # serve dist/ on http://localhost:8080
```

The only sbt project to address explicitly is `frontend`; the root aggregates it.
- `shared.ControlKeys`: A0+B0+C1 held together restart the loop from the piano; they are never judged or sounded, and the gesture is off when the song uses those pitches.
- Loop start: `shared.LoopStart.WaitForKey` holds each run (first start, Restart, every wrap) at its beginning until any key is played; that key only starts the run and is not judged.
- Deployment: `.github/workflows/pages.yml` publishes `dist/` to GitHub Pages on every push to main (repo Settings > Pages > Source must be "GitHub Actions"). The site lives under `/piano-practice-app/`, so pages and assets must keep relative URLs.
- Transport on the practice page: Listen mode (every shown track plays by itself over the whole song, nothing waits; the default on opening) and Practise mode (wait mode inside the loop). Space pauses and resumes, Left/Right seek a beat (Shift: a bar), Home goes to the loop start (none of them while a text field, list or slider has focus); songs opened from the gallery start paused, since the browser keeps audio silent until a key or click. Seeking: click the timeline strip, "Go to bar.beat", drag or wheel on the falling notes (Practise stays inside the loop). "Set loop start/end here" work while paused; dragging inside a loop on the strip slides it, "Previous"/"Next" move it by its own length (`LoopRange.shifted`).
- Background tabs: browsers stop animation frames in a hidden tab, so the practice page also ticks `step` from a worker timer while `document.hidden`; the song and its sound continue, drawing is skipped.
- Easy mode (`Practice.easy`): one needed note finishes a chord; wrong notes still do not advance. The pages have no visible title (a visually hidden `h1` remains; a library song's name sits in the nav line): vertical space is for the piano, so keep new controls compact and in the existing rows.
