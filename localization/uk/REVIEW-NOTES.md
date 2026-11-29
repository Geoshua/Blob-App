# Ukrainian review notes (draft)

Nothing in `uk/` has been reviewed by a native speaker. Check these first.

## Must check first
1. **Gendered past tense.** Ukrainian past-tense verbs agree with the speaker's gender. Where it was natural, sentences avoid it (impersonal «фото вже надіслано», «була обіцянка», «наодинці», «тобі не хотілося»). Three strings still use the masculine generic:
   - `Did you send this person a picture of yourself?` → «Ти надсилав цій людині своє фото?» (feminine: «надсилала»)
   - `Did you already send a picture?` → «Ти вже надсилав фото?» (feminine: «надсилала»)
   - Nothing else should be gendered. Please check the rest too.
   Decide whether to accept the masculine generic, write «надсилав(-ла)» (bad for voice clips), or rephrase.
2. **Openers** use «Здається, …» (it seems). Does «Привіт. Здається, хтось тисне на тебе через фото. Це так?» sound calm and non-leading?
3. **Step 1 title** «Давай разом повільно вдихнемо». Natural spoken?
4. **Block/report button names** in step 4 («Поскаржитися», «Заблокувати») must match the current Ukrainian app interfaces.
5. **Helpline language.** Nummer gegen Kummer answers in German. Many Ukrainian children in Germany will not be comfortable calling in German. Consider whether a Ukrainian-language option should be added next to 116 111 (product decision, not translation).

## Register choices
- Informal «ти» everywhere, as for German «du».
- «Застосунок» for "app" (standard, used by First10). «Додаток» is also common among teenagers.
- «Шантаж» for blackmail, not «вимагання».
- «Наодинці» (alone, ungendered) instead of «сам/сама».

## Less sure about
- `uneasy` → «незатишно» («Із кимось у чаті тобі незатишно?»). Alternative: «тривожно».
- `police.body_other` (new English line for grooming and meeting): «Те, що робить ця людина, — не нормально.» Maybe «неправильно» is softer.
- `checkin_voice_play` «Прочитай мені це». Alternative «Прочитай уголос».
- `finished` «Найважливіші кроки зроблено.» was made impersonal to avoid «ти зробив/зробила».

## Cue lists (`cues.json`)
- Extended from First10's uk draft. Ukrainian only: many children from Ukraine chat in Russian or a mix (surzhyk), which these lists do not cover. A Russian list would be a separate decision.
- No `\b` (JavaScript does not treat Cyrillic as word characters). Short stems such as «школ», «клас» in `share_threat` are matched as substrings on purpose; check for false alarms.
- `alone_probe` needs «вдома» next to «сам/сама/один/одна» to avoid matching «ти сама знаєш».
- Not yet run against the benign test.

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
