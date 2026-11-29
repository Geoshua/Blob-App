# Arabic review notes (draft)

Nothing in `ar/` has been reviewed by a native speaker. Check these first.

## Must check first
1. **Gender.** Arabic second person is gendered. All texts use the masculine "you" as the generic form (أنت، تريد، لست مضطرًا، تقرر). Many girls will get this app. Options: a feminine variant set chosen in setup, or rewording to avoid gendered forms (hard in Arabic). Decide before recording voice clips, because clips multiply with variants.
2. **"Is that right?" openers.** «مرحبًا، يبدو أن أحدًا قد يضغط عليك بالصور. هل هذا صحيح؟» Is «قد» (might) plus the present tense natural, and does it stay non-leading?
3. **Step 1 title** «لنأخذ نفسًا بطيئًا معًا». Natural when spoken? Alternative: «هيا نتنفس ببطء معًا».
4. **"You are not in trouble"** is «أنت لست في ورطة». Check that «ورطة» does not sound like "you are not in a mess" in a dismissive way.
5. **Bidi.** Every "116 111" is wrapped in U+2066 … U+2069 (LRI/PDI) so it does not display as "111 116" inside RTL text. Check it renders correctly on a real device, and that the voice-clip pipeline strips these invisible characters.
6. **Report / Block button names** in step 4 («إبلاغ»، «حظر») must match the Arabic labels of Instagram, Snapchat and WhatsApp on current Android versions.

## Register choices
- MSA throughout, short sentences. Some phrases are close to spoken Levantine and Egyptian usage on purpose (لا بأس، من فضلك).
- Spoken voice clips in MSA may sound formal to children who grew up in Germany speaking dialect. A reviewer should decide whether clips should be recorded in a softer, slightly colloquial MSA.
- «يُغطي كل صورة باللون الأسود» explains the blacking-out. Check that it is clear.

## Less sure about
- `Did you send this person a picture of yourself?` → «صورة لك». Could be read as "a picture for you". Alternative «صورة لنفسك».
- `uneasy` → «بعدم الارتياح». Fine in MSA; children may say «مش مرتاح».
- `checkin_move_blob` «انقل إلى الجهة الأخرى»: TalkBack action; check the imperative form.
- `done` button «انتهيت» (I'm finished). Alternative «تم».
- Grooming and meeting police step: «ما يفعله هذا الشخص ليس مقبولًا» (not acceptable). This English line is new (see the main README), so it needs review in all languages.

## Cue lists (`cues.json`)
- Built from First10's ar draft plus common Levantine, Egyptian and Gulf chat forms. Maghrebi (Darija) forms are not covered.
- Only two Arabizi (Latin-script) forms are included: «swarak» (your pictures) and «efda7ak/afda7ak/bafda7ak» (I will expose you). A reviewer who knows Arabizi chat should add more.
- Patterns are substrings with no word boundary, so short alternatives such as «لو ما» or «اذا ما» in `conditional` can fire inside longer phrases. `conditional` is a weak cue by design, but check it against the benign set.
- Not yet run against the benign test (SPEC-v2.md 10). Until then Arabic has UI and voice but no detection.

## Added 2026-11-29 (machine-written, not yet reviewed)

These texts were added in one pass after the first draft, without a glossary check. Please review them before anything else, because they are now shown in the app when this language is chosen:

- Guide side topics in every scenario file (`"topics"`): "I'm scared", "I already paid", "What if they share it anyway?", "Do I need my parents?", "I don't feel safe", with their reply buttons.
- "Just show me the steps" and the sentence "Please don't delete your own account" at the end of the block step.
- `openers`: `talk`, `save_first_title`, `save_first_body`, `save_first_yes`, `save_first_no`.
- `strings_report.xml`: capture bar, the blob's menu, the home screen's two lines.
- `strings_checkin.xml`: `checkin_more`.

Also open: German and English now say "You didn't do anything wrong" where they said "It is not your fault". The first draft in this language still has the old sentence.

- Also added 2026-11-29 (machine-written): the side topic "Who can come with me?" on the police step, which replaced "Do I need my parents?". It tells the child to take an adult they trust and to call 116 111 if they do not know whom.
- Also added 2026-11-29 (machine-written): four side topics on the Take It Down step: how it works, whether the picture is safe, "it worked", "it didn't work". The step's own text in this language is still the older wording.
