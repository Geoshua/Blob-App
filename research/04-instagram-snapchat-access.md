# Can the app read Instagram and Snapchat messages?

Date: 2026-11-28. Web research only; nothing was tested on a device. Search snippets were read, not the full pages (page extraction was unavailable), so quotes are from snippets.

## Verdict

Yes on Android, for text, through the accessibility service. No official API exists for either app. No primary source confirms it for the current app versions; the evidence is that two commercial products do it today.

## Routes

| Route | Instagram | Snapchat |
|---|---|---|
| Official API | No. The Instagram messaging API serves professional (business, creator) accounts only, needs Meta app review, and delivers messages to a server. | No message API found. |
| Accessibility service (screen text) | Works for competitors: Bark lists "Direct messages (text only), searches" on Android; one Bark help page says "text and pictures in private messages". Qustodio lists Instagram DM under Android social monitoring. | Works for competitors: Bark lists "Direct messages (text chat only), My AI chat, searches" on Android, and says it cannot do this on iOS. Qustodio lists Snapchat too. |
| Notifications | Not checked in this pass. | Text chats can show a preview; snaps (photo, video) show only "sent a Snap". Sources disagree on whether Android shows the text or only "sent a Chat"; it depends on settings. |
| Images | Bark's own pages disagree (text only vs text and pictures). | Bark: text only. Snaps are not covered by any competitor found. |

Sources: bark.us/what-bark-monitors/android-devices; help.bark.us/en/articles/1837261; support.bark.us/en/articles/13461056; help.qustodio.com/hc/en-us/articles/360005217117; developers.facebook.com/docs/instagram-platform (messaging API); help.snapchat.com (Chat Preview article).

## What can take the access away

- **Per-view blocking.** Since Android 14 an app can mark views `accessibilityDataSensitive`; services that are not declared accessibility tools then cannot read them. Google promoted this to developers in December 2025. No source found says Instagram or Snapchat have applied it to chat views. Bark still advertising both apps suggests they have not.
- **Advanced Protection on Android 17** removes the accessibility API from all non-tool apps while the mode is on.
- **Screenshots.** `FLAG_SECURE` does not stop an accessibility service reading text, but it blacks out screenshots, which is how the spec samples images. Which Instagram and Snapchat screens set it: not verified.
- **Layout changes.** Both apps update often; the node structure the adapter relies on will break without notice.

## Consequences for the product

1. Snapchat coverage is text chat only. Snaps, the main way images move on Snapchat, stay invisible. The image-pressure and sextortion paths on Snapchat depend on the text around the snap.
2. Instagram is where most sextortion reports to NCMEC come from (see `01-detection-ml.md`), and it is the better-supported of the two.
3. Instagram and Snapchat run their own parental tools (Family Center on both) that show contacts but not message content. They are no data source for this app.

## Test to settle it (about one hour with one Android phone)

1. Install both apps with test accounts on an Android 15 or 16 phone.
2. Enable a minimal accessibility service that dumps the node tree of `com.instagram.android` and `com.snapchat.android` while a chat is open.
3. Record per app: is message text present in nodes, can incoming and outgoing be told apart, is the contact name readable, are image nodes identifiable, does `takeScreenshot` return a real frame.
4. Record what each app's message notification contains with default settings.
