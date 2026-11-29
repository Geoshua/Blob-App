# Persian review notes (draft)

Nothing in `fa/` has been reviewed by a native speaker. Check these first.

## Must check first
1. **Written vs spoken register.** Texts use standard written forms (می‌توانی، نمی‌خواهی، است). Read aloud, these sound formal; Iranian children speak colloquial Tehrani (می‌تونی، نمی‌خوای، ـه). Two words are already colloquial (باشه، آدم). Decide one register for both screen and voice clips, or a colloquial voice script that differs from the screen text (the spec wants them to match).
2. **Bidi.** Every "116 111" is wrapped in U+2066 … U+2069 (LRI/PDI) so it does not display as "111 116" in RTL text. Check on a device and make sure the voice pipeline strips them. Android may format `%1$d` in `checkin_step_of` with Persian digits; that is fine for step numbers but should be a conscious choice.
3. **"آدم" for "person"** («این آدم»). Natural in speech; «این فرد» or «این شخص» is more neutral in writing. Check it does not sound rude.
4. **Openers** «سلام، به نظر می‌رسد شاید کسی … درست است؟». «به نظر می‌رسد» plus «شاید» may be one hedge too many.
5. **Block/report button names** in step 4 («گزارش»، «مسدود کردن») must match the current Persian Instagram and WhatsApp interfaces.
6. **Dari.** Afghan children read Persian script and will mostly understand, but vocabulary differs (e.g. «موبایل» vs «گوشی»). SPEC-v2.md 10 already notes a Dari review.

## Register choices
- Informal «تو», as for German «du».
- «اخاذی» for blackmail (alternative «باج‌گیری»).
- «بزرگ‌تر» for "adult".
- «قرار» for a meeting with someone from a chat («سر قرار نرو»). Check whether «قرار» sounds like "date"; that may actually fit the situation, but it should be a deliberate choice.

## Less sure about
- `uneasy` → «کسی در یک چت هست که از او حس بدی داری؟»
- `calm.body` «تو به دردسر نمی‌افتی» for "you are not in trouble".
- `secrets.title` is long as a title: «گفتن رازهایی که حس بدی به تو می‌دهند اشکالی ندارد».
- `tid.body` «اثر انگشت» for the image fingerprint (hash). Literal; check it is understood.

## Cue lists (`cues.json`)
- Built from First10's fa draft, mostly colloquial chat forms.
- Every ZWNJ position accepts ZWNJ, a space or nothing; Arabic ي/ك are accepted next to Persian ی/ک.
- A few Finglish (Latin) forms in `image_ref` only (aksat, aksato, axat, axato, filmeto). Add more if a reviewer knows common Finglish chat spellings.
- Not yet run against the benign test.
