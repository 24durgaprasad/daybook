# Daybook: full build plan

One Android app for walking, work, money, schedule and goals. Type or speak; the app files it.
Target: OnePlus Nord CE 6. "Daybook" and ₹ are placeholders until you say otherwise.

## 1. Design (chosen)
- **Dark mode:** design B, Activity. Black, rings, bold numbers.
- **Light mode:** design C, Journal. Warm paper, serif, timeline.
- Reference: `designs.html`. Follows the phone's theme, with a manual switch in Settings.
- The two have different layouts, so each screen is built twice on top of the same data.

| Tab | Dark (Activity) | Light (Journal) |
|---|---|---|
| Today | 3 rings (walk, spend, tasks), steps, next item | Day summary sentence and timeline |
| Money | Total, weekly bars, category tiles | Total, trend, ledger list |
| Plan | Coloured event cards and work log | Month grid, agenda and work log |
| Goals | Ring "medals" | Intentions with progress lines |
| Capture | Floating lime mic button | "Say or type anything" bar |

Extra screens, styled per theme: capture sheet, entry edit, work history by date, search, settings, first-run permissions.

Fonts: Inter (both), Fraunces (light headings). Icons: Lucide.

| Token | Dark | Light |
|---|---|---|
| Background | #000000 | #F6F1E9 |
| Card | #1A1A1D | #FFFDF9 |
| Text | #FFFFFF | #2A241D |
| Accent | #A6F03C | #C2562F |
| Walk / second | #FA114F | #3D6B52 |
| Third | #00D9FF | #5B5387 |

## 2. Architecture
```
Compose UI (ActivityTheme | JournalTheme)
        |
   ViewModels (shared by both themes)
        |  UniFFI
Rust core: parser · database · totals · search · AI queue
        |
     SQLite (on the phone)
```
Kotlin handles everything Android: mic, sensors, notifications, calendar, Keystore, network.
Rust decides what a note means and what is stored. It tells Kotlin which AI request to send.

```
app/src/main/kotlin/…/{ui/activity, ui/journal, ui/shared, vm, platform}
core/src/{lib, parser, db, stats, queue}.rs
```

## 3. Data
| Table | Holds |
|---|---|
| note | Raw text or audio path, time, status (new, filed, needs review) |
| expense | Amount (in paise), category, merchant, time, source |
| work | What was done, date |
| event | Title, start, reminder, phone calendar id |
| goal / goal_progress | Target, deadline, updates |
| walk_day | Date, steps, estimated distance |
| budget | Daily and monthly limits |

Every filed record links back to its note, so a wrong guess can be fixed or undone.

## 4. How capture works
1. Save the note.
2. Rust rules read the simple ones offline.
3. Otherwise Groq, then Gemini. On a rate limit, queue and retry.
4. If still unsure, show it under "Needs review".

Notes that look like money are not sent to Gemini.
Voice: on-device recognition first, Groq Whisper when better accuracy is needed.

## 5. Phases
### Phase 1: Foundation
- Project setup: Gradle, Compose, Rust target, cargo-ndk, UniFFI
- Database and offline parser with unit tests
- Both themes (colours, fonts, shared parts)
- Typed capture and Today screen in both themes
- **Done when:** "spent 120 on tea" shows ₹120 in both themes and survives a restart.

### Phase 2: All screens
- Money, Plan, Goals, edit, delete, search, work history
- Reminders, budgets, export and restore
- **Done when:** you use it for 3 days and a backup restores correctly.

### Phase 3: Voice and AI
- Mic with live waveform, transcription
- Groq and Gemini with fallback and queue; keys in Settings, encrypted with Keystore
- **Done when:** a voice note is filed correctly, and offline notes are processed later.

### Phase 4: Automatic tracking
- Step counter and estimated distance
- Payment notifications into expenses (unclear ones ask you)
- Phone calendar sync
- **Done when:** a morning walk and a payment appear without typing.

### Phase 5: Extras (optional)
- Local model trial (Gemma class, about 2.6 GB)
- Git commits from your computer into the work log
- **Done when:** speed, battery and accuracy are good enough to keep them.

### Phase 6: Release
- Animations, morning and night summaries, app icon, signed APK
- **Done when:** installed and used daily.

## 6. Permissions
Microphone, notifications, exact alarms, physical activity, calendar, notification access (payments), internet.
Each is asked only when its feature is first used.

## 7. Risks
- Groq and Gemini free limits can change. Check your consoles.
- Gemini's free tier may use content to improve Google's products.
- OnePlus battery settings can stop step tracking; exempt the app.
- Payment reading depends on your bank and UPI notification wording.
- Data is only on the phone. Export regularly.

## Status
Phases 1 to 4 and the release build are written. Phase 5 (local model, git work log) is not started.
Steps, payment reading, calendar, reminders and voice still need checking in daily use.
