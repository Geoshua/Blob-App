# Android app

Milestones 1 and 2: capture and flagging. The app reads messages of chat apps from two sources,
scores every received message, and shows message, confidence and verdict on a debug screen.
A flagged message raises a notification. No overlay yet (see `../SPEC-app.md`, build order).

## What it does

- **Notifications** (`NotificationReaderService`): message notifications of the allowlisted apps.
- **Chat screens** (`ScreenReaderService`, an accessibility service): text of the open conversation,
  including messages the user sends.
- Both feed `CaptureHub`, which de-duplicates and keeps the latest 500 messages in memory.

Allowlist: WhatsApp, Instagram, Snapchat, Discord, Telegram, TikTok, Google Messages (`core/AppId.kt`).

Nothing is written to disk and the app holds no internet permission.

## Flagging

Only the cue lists run in the app (`core/detect/`); the classifier of `../text-model` is not on
the phone yet. The cue lists and thresholds are copied from `../text-model` at build time.

1. Each received message is matched against the 16 cues. Messages sent from the phone are not scored.
2. Per chat, the cues (not the text) of the last 12 received messages are kept.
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

## Flavours

| Flavour | Package | Message text |
|---|---|---|
| `demo` | `com.geoshua.childsafety.demo` | shown, logged to logcat, exportable through the share sheet |
| `pilot` | `com.geoshua.childsafety` | never shown, logged or exported |

## Build

Needs JDK 17+ and the Android SDK (platform 35). Set `sdk.dir` in `local.properties`.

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
- `capture/`: the two Android services, the hub and the flag notification.
- `ui/`: status and debug screen.
