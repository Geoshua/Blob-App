# Safety Buddy: current feature spec

Date: 2026-11-29. State of commit `22342e6` on `main`.

> **Newer than this file:** the working tree contains SPEC-v2 build stages 1 to 4 (movable blob, dialog with tail, Urgent opener, guide steps, voice pipeline, new look, minimum Android 11). Sections 2.4 to 2.7 below describe the older card and are replaced by `SPEC-v2.md` 3 to 6 and `android/README.md`, "Check-in".

This file describes what the Android app **does today**. `SPEC-app.md` describes the target; where the two differ, this file says so. The help website (`SPEC-web.md`) is not built.

## 1. In one paragraph

Safety Buddy reads chat messages on the phone from two sources: notifications, and the open chat screen. It checks every received message against hand-written cue lists in English and German, scores the chat for sextortion, blackmail and grooming, and flags the message that completes a pattern. A risk engine keeps a score per contact and decides whether to check in with the child. If it does, a small breathing "blob" appears over the chat app. The child can open it and answer up to four tap questions. Depending on the answers, the app says thank you, gives a tip, or shows the first three things to do and opens a help guide. Nothing is sent anywhere, and no message text is ever written to storage.

## 2. Features

### 2.1 Capture

| Source | What it reads | Direction |
|---|---|---|
| Notifications (`NotificationReaderService`) | `MessagingStyle` messages and conversation title; plain notifications as a fallback | Incoming, plus the child's own replies where the app includes them in the notification |
| Chat screens (`ScreenReaderService`, accessibility) | Text bubbles of the open conversation, 400 ms after the screen settles | Bubble near the right edge = outgoing, near the left = incoming, centred = unknown |

- **Apps:** WhatsApp, Instagram, Snapchat, Discord, Telegram, TikTok, Google Messages. Everything else is ignored. WhatsApp and Instagram have view-id hints; the others use the layout heuristic only.
- **Contact key:** HMAC-SHA256 of app and conversation title, with a key held in the Android Keystore. The title itself is not kept (except in demo builds, for the debug screen).
- **Duplicates:** a message with its own timestamp is delivered once. The same text from the same contact within 2 minutes counts once, whichever source saw it.
- **Memory:** the latest 500 messages, in RAM only.
- **Not on a device yet:** whether each chat app actually exposes its message bubbles has not been checked. "Log screen layout of chat apps" (demo build) prints the screen tree to logcat to find out.

### 2.2 Flagging (detection)

- **Cue lists:** 16 cues (for example `image_ref`, `share_threat`, `payment_demand`, `deadline`, `silence`, `age_probe`, `meet_push`), copied at build time from `text-model/cues.json`.
- **Window:** per chat, the cues (not the text) of the other party's last 12 messages. Messages the child sends are not scored.
- **Scoring:** `RuleScorer` is a port of `text-model/rules.py`; `RuleParityTest` keeps the two in step.

| Type | Flags when | Threshold |
|---|---|---|
| Sextortion | picture reference with a share threat or a demand for more pictures; or picture, payment and deadline / "or else"; or picture, violence and pressure | 0.30 |
| Blackmail | secrecy and "or else" together with violence, a share threat or payment | 0.87 |
| Grooming | two or more different warning signs from the same chat | 0.30 |

- **Flag notification:** a flagged message raises a notification. Demo: type, confidence, sender, cues. Pilot: "Tap to open Safety Buddy" only.
- **Not on the phone:** the text classifier and the image (nudity) model. Only the cue lists run.

### 2.3 Risk engine: whether to check in

Every scored message updates a per-contact score and returns one decision.

| Decision | When | What the child sees |
|---|---|---|
| **Urgent** (sextortion) | The chat's recent cues contain a picture reference **and** a share threat **and** one of payment, deadline or "or else" | Blob with "Hey, got a second?" within 3 s; caps and trust mark ignored |
| **CheckIn** | Contact score ≥ 4.5 | Blob with "Hey, got a second?" |
| **Peek** | The message was flagged, or score ≥ 2.0 | Blob only, no words |
| None | Anything else | Nothing |

- **Score:** sum of cue weights; halves every 48 hours; ×1.5 for contacts first seen in the last 14 days; ×0.5 in group chats.
- **Caps (pilot build):** one check-in per contact per 24 h; two per week in total; none for 7 days for a contact the child marked "someone I trust". The demo build has no caps.
- **Why a flag alone only peeks:** with flags opening a check-in, 9 of the 210 public benign test chats reached one (for example an uncle sending birthday money as "our little secret"). Their highest score is 3.9, hence 4.5.
- **Scenario:** picked from the chat's cues: sextortion, meeting, image pressure, grooming signs, or the general "unsure" tree.
- **Settings:** `android/app/src/main/assets/risk/config.json` (weights, thresholds, hard combinations, caps).
- **Stored:** contact key, score, last cue names, last check-in time, trust mark. No text. File in `noBackupFilesDir`, so not in backups.

### 2.4 Check-in timing

- Waits until the keyboard has been closed for 3 s, so typing is not interrupted. Shows after 20 s at the latest (Urgent: 3 s).
- Never on the lock screen or with the screen off.
- One check-in at a time. An Urgent replaces a check-in that is still waiting.
- "Not now", swiping the bubble away, or "Stop" leaves that contact alone for 24 hours. Urgent comes back once after 10 minutes, then stops.

### 2.5 The blob and the card

- Drawn over any app by the accessibility service. Chat screen reading must be on.
- **Peek:** bottom right, above the message field; the chat stays usable underneath.
- **Card:** opens on tap, at the bottom of the screen, takes focus while open.
- **Blob moods:** curious (peeking), listening (questions), caring (outcome). Calm colours, slow motion, stops when the system turns animations off, one short haptic at most.
- **Shoulder-surfing rule:** nothing on screen names danger, the contact or a message.
- **Accessibility:** buttons at least 48 dp, text scales with the system font, TalkBack description on the blob.
- **Guard:** taps in the first 400 ms of each screen are ignored, so the tap that opened the card cannot answer it.

### 2.6 Questionnaire

Six trees, each in German and English (the phone's language decides; anything not German gets English):

| Scenario | Asks about | Flags it can set |
|---|---|---|
| Sextortion | pressure or fear, demand for money, picture sent, wants an adult | `threat_made`, `payment_demanded`, `image_sent`, `wants_adult` |
| Image pressure | asked for pictures, picture already sent, wants an adult | `image_sent`, `wants_adult` |
| Unwanted image | received a picture they did not want, wants an adult | `wants_adult` |
| Grooming signs | feels uneasy, knows the person offline, asked to keep a secret, wants an adult | `knows_person_offline`, `wants_adult` |
| Meeting | someone wants to meet, met before, meeting planned, wants an adult | `knows_person_offline`, `meeting_planned`, `wants_adult` |
| Unsure | something bothering them, threatened, wants an adult | `threat_made`, `wants_adult` |

- At most 4 questions, one per screen, three tap answers each: Yes, No, "I don't know / don't want to say". An icon on every answer. Back and Stop on every question.
- **Endings:**
  - **All OK:** thank you, plus "This is someone I trust" (no check-ins for that contact for a week).
  - **Unsure:** a two-line tip (stop answering; talk to an adult or call 116 111), plus "Show me more".
  - **Needs help:** the first three actions on the card itself, so they work offline (for sextortion: not your fault; don't pay or send more; don't delete the chat), plus "Show me what to do".
- Flags live only for the session and are dropped after the hand-off.
- **Wording is a placeholder** until a helpline and a child psychologist have reviewed it.
- Files: `android/app/src/main/assets/questionnaire/<scenario>.<de|en>.json`. `QuestionnaireTest` checks the rules and that both languages have the same shape.

### 2.7 Hand-off

- Builds the URL of `SPEC-app.md` 3.7 with the payload in the fragment: `#v=1&s=sextortion&f=image_sent,payment_demanded&l=de&p=instagram`. Every value comes from a fixed list; there is no way to pass text, names, contact keys or times.
- **Today:** no help site is hosted (`HELP_BASE_URL` is empty), so the hand-off opens the **built-in guide**: the scenario's first actions, "tell an adult you trust", Nummer gegen Kummer 116 111 with a call button, 110 for danger right now, and a Leave button that goes to the home screen. The guide is kept out of recent apps. Demo builds also show the URL a real hand-off would open.
- **Missing from the payload:** age band (`a`) and region (`r`); they need the setup flow.

### 2.8 Main screen (status and debug)

- Status of notification access, chat screen reading and alerts, with buttons to the settings pages (including "allow restricted settings" for sideloaded apps on Android 13+).
- **Try a check-in:** pick a scenario; the blob appears a few seconds later. Used for the stage demo and so the child has seen the blob once.
- Counters (scored, flagged by type), list of captured messages with verdict, "show flagged only", flags by sender.
- Demo build only: message text, last check-in decision, screen-tree logging, export of the buffer as JSON lines.

## 3. Builds

| | `demo` | `pilot` |
|---|---|---|
| Package | `com.geoshua.childsafety.demo` | `com.geoshua.childsafety` |
| Message text on screen, in logcat, export | yes | never |
| Flag notification | type, confidence, sender, cues | neutral line |
| Check-in caps | off | on |

Android 10 (API 29) and newer; built against API 35. No internet permission. Build: `./gradlew testDemoDebugUnitTest lintDemoDebug assembleDemoDebug` in `android/`.

## 4. Privacy as built

- **Never stored:** message text, images, conversation titles, contact names.
- **Stored (app-private, not backed up):** the per-contact risk rows of 2.3 and the HMAC key in the Keystore.
- **In RAM only:** the last 500 messages, the cue window per chat, the questionnaire session.
- **Leaves the phone:** nothing. The only outbound path is a help page the child opens, and today that is the built-in guide.
- App backup is off.

## 5. Not built yet (compared with SPEC-app.md)

| Spec item | Status |
|---|---|
| Setup flow (age band, language, region, guided permissions) | Missing; permissions are switched on from the main screen |
| Status screen with pause, covered apps, "can't see this app" counter | Missing; the debug screen stands in |
| Persistent notification | Missing |
| Screen sharing / casting detection | Missing; the blob only holds back on the lock screen |
| Check-in log (time, scenario, outcome) | Missing |
| Image sampler and ONNX image detector | Missing (model exists in `image-model/`) |
| Text classifier | Missing (not trained) |
| Help website and hosted hand-off | Missing; built-in guide instead |
| Evidence screenshots (`SPEC-web.md` 9.1) | Missing |
| Jetpack Compose, Room, Chrome Custom Tab | Replaced by plain Views, a JSON file and the default browser; same behaviour |

## 6. Known limits

- **Chat-app layouts are untested on real apps.** The left/right heuristic may misread some apps.
- **Scrolling far up** in a chat reports old messages as new.
- **Threat recall is unmeasured here.** The threatening test chats are in the private repository; only false alarms on the 210 public benign chats were checked.
- **Region and age** are not known, so the guide always shows German helplines.
- **Android 16:** the cue lists compile without `UNICODE_CHARACTER_CLASS` there (ICU rejects it); ICU's `\w` and `\b` are Unicode anyway.

## 7. Tests

88 unit tests, run on the JVM without a device: capture (normaliser, screen extraction, de-duplication, contact keys), detection (rule parity with Python, flag engine), risk engine (decisions, decay, caps, trust, persistence, and no benign persona chat reaching a check-in), controller (timings, snooze, Urgent re-offer, fake clock), questionnaire (all 12 trees valid, languages match, flags), payload (enum-only property test). The full sextortion flow, from the blob to the built-in guide, was checked by hand on an Android 16 emulator.
