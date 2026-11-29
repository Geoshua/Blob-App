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
