# Spanish review notes (draft)

Nothing in `es/` has been reviewed by a native speaker. Check these first.

## Must check first
1. **Gendered adjectives.** Spanish adjectives about the child are gendered (solo/sola, seguro/segura, incómodo/incómoda). Texts were rephrased to avoid them:
   - "alone" → «sin compañía» / «sin ayuda»
   - "I'm not sure" → «No lo tengo claro»
   - "uneasy" → «te hace sentir mal»
   - "together" (breathing) → «a la vez»
   Check these still sound natural and do not change the meaning.
2. **Neutral Spanish vs Spain.** Children in Germany with Spanish come from Spain and from Latin America. Choices: «tú» without «vosotros», «teléfono» not «móvil/celular», «app». «Date prisa» in `calm.extra` is more Spain; Latin American children might say «apurarte». Reviewer to pick a neutral option.
3. **Openers** «Oye, parece que alguien podría estar presionándote con fotos. ¿Es así?». Check tone; «Oye» may sound abrupt to some.
4. **«No estás en problemas»** for "you are not in trouble". Fine in Latin America; in Spain «no te vas a meter en un lío» may sound more natural.

## Register choices
- Informal «tú» everywhere.
- «Chantaje» for blackmail.
- «Denunciar» for both platform report and police report, matching Instagram.

## Less sure about
- `Is a meeting already planned?` → «¿Ya está planeado el encuentro?»
- `Have you met this person before` → «¿Ya habías visto a esta persona antes, fuera de internet?»
- `checkin_voice_play` «Léemelo».
- `done` «Listo».
- `police.body_other` (new English line for grooming and meeting): «Lo que hace esta persona no está bien.»

## Cue lists (`cues.json`)
- Written from scratch; First10 had no Spanish rules.
- Accents are optional ([aá]) because chat text often drops them.
- `\b` is used only next to ASCII letters, because JavaScript does not treat á, é, ñ as word characters.
- Mixes Spain and Latin American chat words (pasta/plata, coche/carro, cole/insti, Bizum). Check for regional words that are missing.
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
