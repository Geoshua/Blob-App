# Android app

Capture, flagging and the check-in. The app reads messages of chat apps from two sources,
scores every received message, and shows message, confidence and verdict on a debug screen.
A flagged message raises a notification. The risk engine then decides whether to check in with
the child: a blob appears over the chat, asks a few tap questions and, if needed, hands off to
the help page (`../SPEC-app.md`, 3.3 to 3.7).

## What it does

- **Notifications** (`NotificationReaderService`): message notifications of the allowlisted apps.
- **Chat screens** (`ScreenReaderService`, an accessibility service): text of the open conversation,
  including messages the user sends.
- Both feed `CaptureHub`, which de-duplicates and keeps the latest 500 messages in memory.

Allowlist: WhatsApp, Instagram, Snapchat, Discord, Telegram, TikTok, Google Messages (`core/AppId.kt`).

Nothing is written to disk and the app holds no internet permission.

## Flagging

The cue lists decide (`core/detect/`). First10's stage model can run next to them as a second
opinion (`core/detect/model/`, `capture/OnnxStageModel.kt`, `../SPEC-v2.1.md` section 1). The cue
lists, thresholds and `fusion.json` are copied from `../text-model` at build time.

**Stage model.** `app/src/main/assets/model/model.onnx` (118 MB) is not in git. Copy it from
First10 (`Protect-sonion/app/src/main/assets/model/model.onnx`); the small files next to it
(`head.bin`, `vocab.tsv`, `thresholds.json`) are checked in. Without the file the app builds and
runs on rules alone. `text-model/fusion.json` sets what the model does:

| `mode` | Effect |
|---|---|
| `off` | Model not run |
| `shadow` (now) | Model runs on a background thread; its scores appear under each message on the debug screen and in logcat; decisions are made by rules alone |
| `on` | Fused cues: the model backs rule hits ("strong") and adds share-threat, payment and deadline cues the rules missed, at half weight |

If the model fails to load or run, the app falls back to rules alone and says so on the debug screen.

**Category model.** `app/src/main/assets/model/category.onnx` (118 MB, not in git) is built by
`../text-model/dataset/export_category.py`; copy it in from `../text-model/dataset/pilot/model/`.
Without the file the app runs as before. It reads the last 10 messages of a chat, both sides
(text held in memory only), after every received message and names one of seven threat
categories or harmless (`core/detect/model/CategoryModel.kt`, `capture/OnnxCategoryModel.kt`).
`text-model/category.json` sets what it does:

| `mode` | Effect |
|---|---|
| `off` | Model not run |
| `shadow` (pilot flavour) | Model runs; its reading (`chat: blackmail 0.99`) appears under each message on the debug screen and in logcat; it decides nothing |
| `on` (demo flavour, via `demo_mode`) | It can flag a message the rules did not flag |

- **Alert rule:** threat share at least 0.98 on one received message, or 0.93 on two in a row. A
  chat alerts once, and again only after it has calmed down.
- **A model-only flag is weak on purpose:** it raises a peek at most, never an urgent check-in,
  not in group chats, and it does not override a contact the child asked for quiet about.
- **Flag type:** the three types the app knows (sextortion; blackmail for blackmail, threat and
  scam; grooming for grooming, image pressure and emotional coercion). The precise category is
  shown in the demo notification and on the debug screen.
- **Limit:** trained and tested on LLM-written chats only. Keep the pilot flavour on `shadow`
  until it has been checked against real chats.

1. Each received message is matched against the 16 cues. Messages sent from the phone are not scored.
2. Per chat, the cues (not the text) of the last 12 received messages are kept, with their times.
   The newest messages at most 10 minutes apart (6 at most) are the **burst**; in a group chat the
   burst is the message alone, because the senders of the others are not known.
3. That window is scored per type by `RuleScorer`, a port of `text-model/rules.py`.
4. The message is judged for the types its own cues count towards. Its confidence is the window
   score of the type furthest above its threshold. It is flagged if that score reaches the threshold.

| Type | Flags when | Threshold |
|---|---|---|
| `sextortion` | picture reference with a threat to share or a demand for more (0.85; 0.97 with a deadline, "or else", secrecy or payment); or picture reference, payment and "or else"/deadline (0.85); or picture reference, violence and pressure (0.6) | 0.30 |
| `blackmail` | secrecy and "or else" together with violence, a share threat or payment (0.92). A threat with a demand but without secrecy scores 0.85 and is not flagged | 0.87 |
| `grooming` | two different warning signs from the same chat (0.6), three (0.8), four or more (0.92) | 0.30 |

A message without any cue has confidence 0. The confidence is a rule score, not a probability.

`FlagLog` counts scored and flagged messages, per type and per chat. `FlagNotifier` raises the
notification: type, confidence, sender and cues in the demo build, a neutral line in the pilot build.

After changing `cues.json` or `rules.py`, run `python3 ../text-model/export_parity.py`;
`RuleParityTest` then checks the Kotlin port against the Python scores.

## Check-in

What happens after a message is scored:

1. **Risk engine** (`core/risk/`): keeps a score per contact (cue weights, half-life 48 h, ×1.5 for
   contacts first seen in the last 14 days, ×0.5 in groups). Settings are in `assets/risk/config.json`.
   - A picture reference with a share threat and payment, a deadline or "or else" in the same chat
     gives **Urgent** (sextortion).
   - Score ≥ 4.5 gives **CheckIn**. A flagged message, or score ≥ 2.0, gives **Peek**.
   - Caps (pilot only): one check-in per contact per day, two per week, none for 7 days for a
     contact the child trusts. Urgent ignores them. Rows are stored content-free in
     `noBackupFilesDir/risk.json`.
2. **Controller** (`core/intervene/`): waits until the keyboard has been closed for 3 s (20 s at most;
   Urgent 3 s), never on the lock screen. "Not now", a swipe or "Stop" snooze that contact for 24 h;
   Urgent comes back once after 10 minutes.
3. **Blob and dialog** (`intervention/CheckInOverlay`, SPEC-v2 4): drawn by the accessibility service, so
   chat screen reading must be on. The blob has its own window: drag it anywhere and it snaps to the
   nearer side. The dialog opens beside it, on the side with room, joined by a tail
   (`core/intervene/Placement`). Tapping or dragging the blob puts the dialog away; tapping again
   continues on the same screen. "Not now" dismisses the blob.
4. **Session** (`core/intervene/CheckInSession`): Urgent opens on "Hey, this looks like it could be ...
   Is that right?"; yes goes straight into the guide. Other check-ins start with the questionnaire
   (`assets/questionnaire/`, at most 4 tap questions).
5. **Guide** (`core/guide/`, `assets/guide/<scenario>.<lang>.json`): up to 7 steps in the dialog, picked by
   scenario and answers (for example Take It Down only if a picture was sent). Buttons dial 116 111
   or 110, open the chat app, or open Take It Down. The evidence and report buttons are hidden until
   those stages are built; `HELP_BASE_URL` is still empty, so "show me more online" is hidden too.
6. **Voice** (`intervention/VoicePlayer`, SPEC-v2 6): plays pre-recorded clips from `assets/voice/`. None
   are recorded yet, so the speaker button is hidden. To record: put a voice id into
   `../tools/voice/voices.json`, set `ELEVENLABS_API_KEY`, run
   `python ../tools/voice/generate.py --write`. Clips start by themselves only with headphones.
7. **Look** (`core/design/Palette`, `intervention/Design`): the "Still water" scheme of SPEC-v2 3. Put
   `AtkinsonHyperlegibleNext-Regular.ttf` and `-SemiBold.ttf` into `assets/fonts/` to use that typeface;
   without them the system font is used.

To see it without a threatening chat: "Try a check-in" on the main screen. The first entry is the
Urgent path. The blob appears a few seconds later.

The wording of questions and steps is a placeholder until it has been reviewed. Translations for
five more languages are drafts in `../localization/`, not yet in the app.

## Flavours

| Flavour | Package | Message text |
|---|---|---|
| `demo` | `com.geoshua.childsafety.demo` | shown, logged to logcat, exportable through the share sheet; check-in caps off |
| `pilot` | `com.geoshua.childsafety` | never shown, logged or exported; check-in caps on |

## Build

Needs JDK 17+ and the Android SDK (platform 35). Runs on Android 11 and newer. Set `sdk.dir` in `local.properties`.

    ./gradlew testDemoDebugUnitTest lintDemoDebug assembleDemoDebug

APK: `app/build/outputs/apk/demo/debug/app-demo-debug.apk`

## Install and switch on

1. `adb install -r app-demo-debug.apk`, or copy the file to the phone and open it.
2. Open Safety Buddy. On Android 13+ a sideloaded app must first be allowed restricted settings:
   tap "App info", then the three-dot menu, then "Allow restricted settings".
   (The menu entry appears only after you have tried once to switch on one of the two accesses.)
3. Tap "Open notification access" and switch Safety Buddy on.
4. Tap "Open accessibility settings" and switch on "Safety Buddy: chat screens".
5. Allow notifications when the app asks, otherwise no flag alert is shown.
6. Send yourself a message from a second account, then open that chat. Both should appear in the list.
7. To see a flag, send from the second account: "this stays between us ok", then "how old are you?".

## Checking a chat app

Without adb (demo build): open the chat app, send and receive a message, return to Safety Buddy
and tap "Share diagnostics". The report lists every notification and screen read of the chat
apps with the reason it was kept or dropped, and the latest screen layout of one app.

With adb:

Tick "Log screen layout of chat apps", open a chat, then:

    adb logcat -s ScreenTree CaptureHub ScreenReader NotificationReader

`ScreenTree` prints every text node with its view id and position. Use it to see whether an app
exposes its messages at all and to add exact view ids to `AppHints` in `core/ScreenExtractor.kt`.

## Layout

- `core/`: plain Kotlin, no Android imports, covered by unit tests in `src/test`.
- `core/detect/`: cue matching, rule scores, verdict per message, counters.
- `core/risk/`, `core/intervene/`, `core/questionnaire/`, `core/handoff/`: the check-in, plain Kotlin.
- `capture/`: the two Android services, the hub and the flag notification.
- `intervention/`: overlay, blob, hand-off, and the hub that connects them.
- `ui/`: home screen (status, help, settings), the debug page of the demo build, settings, who can help, report screens.

## Not built yet (SPEC-v2.md build order)

- Stage 5: evidence mode and log. Stage 6: police report. Stage 7: setup flow and status screen
  (age band and region are never in the payload yet). Stage 8: the five draft languages.
- Voice clips (needs an ElevenLabs key) and the Atkinson Hyperlegible font files.
- Screen sharing and casting are not detected; the blob is only held back on the lock screen.
- Right-to-left layout of the dialog, the "110 first" order for a planned meeting.
- Check-in log (time, scenario, outcome), image sampler, text model.

## Evidence and report (SPEC-v2.1.md sections 3 and 4)

- **Only on the child's tap.** "Save the chat" in the guide opens capture mode: the dialog goes away, the blob docks at the bottom, and each tap on "Save this view" stores one screenshot of the chat app in front. `evidence/EvidenceCapturer.kt` plans the mask from the accessibility tree before the screenshot is taken, blacks out every picture before anything is encoded, and refuses the capture if the screen changed in between.
- **Stored** encrypted in `noBackupFilesDir` with a Keystore key, as a hash-chained log signed with a Keystore ECDSA key (`core/evidence/`, `evidence/CaseRepo.kt`). No timestamp server: each entry keeps phone time, time zone, the auto-time setting, time since boot and the boot count.
- **Report** (`ui/EvidenceReportActivity.kt`): fields for the Onlinewache form, payment details found in the saved messages, a German statement, PDF and ZIP export through the share sheet (wiped after 24 h), and "Delete everything".
- **Not run on a device yet:** screenshot capture, bitmap masking, Keystore, PDF and sharing.

## Recording the app

The saved-chats list and both report pages block screenshots and screen recording (`FLAG_SECURE`), because they show conversation names, the child's own words and saved chat copies. That protection is **on in the pilot build and off in the demo build** (`SCREEN_PROTECTION` in `app/build.gradle.kts`, applied by `ui/ScreenProtection.kt`), so the demo build can be recorded for a presentation. Record only with made-up chats.
