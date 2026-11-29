# Kurdish (Kurmanji) review notes (draft)

Nothing in `kmr/` has been reviewed by a native speaker. This is the least certain of the five drafts: grammar (ergative past tense, ezafe, oblique forms) and word choice all need a full review, not spot checks.

## Must check first
1. **Ergative constructions in the past tense.** Questions like «Te wêneyekî xwe ji vî kesî re şand?», «Kesekî wêneyek ji te re şand …», «Kesekî gef li te xwariye?», «Te berê vî kesî … dîtiye?» use ergative agreement. Please check agent/object forms and verb agreement.
2. **Loanwords "chat" and "app".** Kept because children use them, but they are written in Kurmanji inflection (chatê, chatekê, appê). Decide on «chat/çet/sohbet» and «app/sepan» once, then apply everywhere.
3. **Platform button names.** No major app has a Kurmanji interface, so «Şikayet» and «Blok» in step 4 will not match the real buttons (children will see German, Turkish or English). Consider saying "tap the button for reporting, then the one for blocking" instead of quoting button names.
4. **Helpline language.** Nummer gegen Kummer answers in German. Product decision whether to point Kurmanji speakers to anything else.
5. **Openers** «Silav, wisa xuya dike ku dibe ku kesek … Rast e?». Two hedges in a row («wisa xuya dike ku» + «dibe ku»); one may be enough.

## Register and dialect choices
- Kurmanji as spoken by Kurds from Turkey and Syria (the largest Kurdish groups in Germany), standard Hawar spelling with ê î û ş ç.
- Informal «tu».
- Numbers stay Western digits.

## Less sure about
- `calm.title` «Were em bi hev re hêdî bêhnê bistînin» (breathe slowly together).
- `calm.extra` «Wext dayînên weha tenê fêlek in ji bo zextê» (deadlines are a pressure trick). Probably clumsy.
- `uneasy` → «hesteke nebaş dide te» (gives you a bad feeling).
- `Is a meeting already planned?` → «Hûn jixwe ji bo hevdîtinekê li hev kirine?»
- `tid.body` «şopa tiliyê» (fingerprint) for the image hash.
- `support.body` «Belaş e û bênav e» (free and anonymous), «fatûreya telefonê» (phone bill).
- `done` «Temam», `next` «Pêşve», `got_it` «Min fêm kir».
- `checkin_step_of` «Gav %1$d ji %2$d».

## Cue lists (`cues.json`)
- Written from scratch; First10 has no Kurmanji rules.
- Chat text often drops diacritics, so ê/e, î/i, û/u, ş/s, ç/c are matched as character classes.
- Kurmanji is verb-final: threat patterns need both "verb … target" and "target … verb" orders. Only the most common ones are covered.
- Many Kurmanji speakers in Germany chat in Turkish or German. Those chats are not covered by this list.
- `conditional` includes «an na» (or else / or not). It is common in ordinary text; check its false-alarm rate.
- Not yet run against the benign test.

## Added 2026-11-29 (machine-written, not yet reviewed)

These texts were added in one pass after the first draft, without a glossary check. Please review them before anything else, because they are now shown in the app when this language is chosen:

- Guide side topics in every scenario file (`"topics"`): "I'm scared", "I already paid", "What if they share it anyway?", "Do I need my parents?", "I don't feel safe", with their reply buttons.
- "Just show me the steps" and the sentence "Please don't delete your own account" at the end of the block step.
- `openers`: `talk`, `save_first_title`, `save_first_body`, `save_first_yes`, `save_first_no`.
- `strings_report.xml`: capture bar, the blob's menu, the home screen's two lines.
- `strings_checkin.xml`: `checkin_more`.

Also open: German and English now say "You didn't do anything wrong" where they said "It is not your fault". The first draft in this language still has the old sentence.

Kurmanji in particular: the added sentences use simple constructions and may contain grammar or word-choice errors (for example the words chosen for "chat", "save", "report to the police"). Treat every added line as a suggestion.

- Also added 2026-11-29 (machine-written): the side topic "Who can come with me?" on the police step, which replaced "Do I need my parents?". It tells the child to take an adult they trust and to call 116 111 if they do not know whom.
- Also added 2026-11-29 (machine-written): four side topics on the Take It Down step: how it works, whether the picture is safe, "it worked", "it didn't work". The step's own text in this language is still the older wording.
