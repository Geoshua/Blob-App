# Android app

Milestone 1: the capture layer. The app reads messages of chat apps from two sources and
shows them on a debug screen. No detection, no overlay yet (see `../SPEC-app.md`, build order).

## What it does

- **Notifications** (`NotificationReaderService`): message notifications of the allowlisted apps.
- **Chat screens** (`ScreenReaderService`, an accessibility service): text of the open conversation,
  including messages the user sends.
- Both feed `CaptureHub`, which de-duplicates and keeps the latest 500 messages in memory.

Allowlist: WhatsApp, Instagram, Snapchat, Discord, Telegram, TikTok, Google Messages (`core/AppId.kt`).

Nothing is written to disk and the app holds no internet permission.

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
5. Send yourself a message from a second account, then open that chat. Both should appear in the list.

## Checking a chat app

Tick "Log screen layout of chat apps", open a chat, then:

    adb logcat -s ScreenTree CaptureHub ScreenReader NotificationReader

`ScreenTree` prints every text node with its view id and position. Use it to see whether an app
exposes its messages at all and to add exact view ids to `AppHints` in `core/ScreenExtractor.kt`.

## Layout

- `core/`: plain Kotlin, no Android imports, covered by unit tests in `src/test`.
- `capture/`: the two Android services and the hub.
- `ui/`: status and debug screen.
