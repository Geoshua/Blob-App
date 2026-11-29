# Localization drafts

Draft texts for Arabic (`ar`), Ukrainian (`uk`), Persian (`fa`), Kurdish Kurmanji (`kmr`) and Spanish (`es`), plus the English and German guide sources they were translated from (SPEC-v2.md sections 5 and 10).

**Everything here is an unreviewed draft.** No native speaker, helpline or child psychologist has checked any of it. Every file carries `"draft": true`. Nothing here is used by the app yet; files move into `assets/` and `res/` only after review.

> **2026-11-29: these drafts are now used by the app** (still unreviewed, marked as drafts in the settings; `SPEC-v2.1.md` section 10). The copies in `android/app/src/main/assets/` and `android/app/src/main/res/values-<lang>/` were made from this folder and then extended with the side topics, the "talk" button, the save-first offer, the capture bar and the blob's menu; the same extensions were written back here, and `source/guide/` was refreshed from the app's English and German files. New per language: `strings_report.xml`.
>
> `check.py` still expects the guide format from before the side topics and reports every `topic` and `compact` button and the new opener keys as errors. The structure is now checked by `DraftLanguagesTest` in the Android unit tests instead.

## What is here

```
localization/
  source/guide/              English + German guide sources (new, written from SPEC-v2.md 5.1-5.4)
    <scenario>.en.json / .de.json      six scenarios
    openers.en.json / openers.de.json  Urgent-opener texts
  <lang>/                    one folder per target language
    questionnaire/<scenario>.<lang>.json   6 question trees
    guide/<scenario>.<lang>.json           6 guides
    guide/openers.<lang>.json              Urgent openers
    strings_checkin.xml                    check-in dialog strings
    cues.json                              16 detection cues
    glossary.md                            key terms and why
    REVIEW-NOTES.md                        what a reviewer must check first
  check.py                   validator
```

Scenarios: `sextortion`, `image_pressure`, `unwanted_image`, `grooming_signs`, `meeting`, `unsure`.

## How it maps to the app

| Here | Goes to | Notes |
|---|---|---|
| `<lang>/questionnaire/*.json` | `android/app/src/main/assets/questionnaire/` | Same nodes, ids, icons, `next` and `set` as English; only `label`, `text`, `lines` are translated. `id` is `<scenario>.<lang>`. The `note` field stays in English. |
| `source/guide/*.json`, `<lang>/guide/*.json` | `android/app/src/main/assets/guide/` | Schema below. |
| `<lang>/strings_checkin.xml` | `res/values-ar/`, `values-uk/`, `values-fa/`, `values-b+kmr/`, `values-es/` | Same string names and placeholders as `res/values/strings_checkin.xml` (the current 13-string v2 file). |
| `<lang>/cues.json` | `text-model/cues.json` gains an `<lang>` list per cue | Same 16 cue names. Each language must pass the benign test before detection is switched on (SPEC-v2.md 10). |

## Guide schema (as agreed for the parser)

- `guide/<scenario>.<lang>.json`: `{id, version: 1, draft: true, steps: [...]}`.
- Step ids are fixed: `calm`, `dont_pay`, `evidence`, `block`, `take_it_down`, `police`, `support`, with fixed icons (heart, ban, clipboard, user-x, image-off, shield, users). The scenario variants of step 2 (2′–2⁗) keep the id `dont_pay` and only change title and body.
- Every action has `kind` and `label`; `jump` has `to`, `call` has `number` (`116111` or `110`). The last step (always `support`) ends with `done`.
- Conditions: sextortion `take_it_down` shows if `image_sent` or q3 was answered unsure; image_pressure `take_it_down` if `image_sent` or q2 unsure; meeting `police` only if `meeting_planned`. Every `support` step has `front_if_flag: "wants_adult"` with `front_title`.
- `guide/openers.<lang>.json`: `{draft, yes, no, unsure, no_end, finished, openers: {<scenario>: text}}`. Each opener is one full sentence so it can be recorded as one voice clip and translated with correct grammar, rather than a template with a blank.

Translated guide files are identical to English except `title`, `body`, `extra.text`, `front_title`, action `label`s and the opener strings.

### Decisions in the sources the spec did not spell out
- **New English lines** (not in SPEC-v2.md; need the same review as everything else): the bodies of the four step-2 variants (no pictures, don't forward, secrets, meeting) and the five opener sentences other than sextortion. `finished` ("You did the important steps.") comes from SPEC-v2.md 3.7.
- **Police step for grooming and meeting** says "What this person is doing is not okay." instead of "Blackmail is a crime.", because there is usually no blackmail in those scenarios.
- **Not expressible in the agreed schema**, so left to the guide engine: meeting's support step listing 110 first when `meeting_planned` (SPEC-v2.md 5.3), the "Show me more online" hand-off when `HELP_BASE_URL` is set (5.3), and the unsure scenario's police step linking to the Onlinewache general form.
- German texts were written fresh in the calm style of the existing German questionnaire.

## Things that apply to every language
- **Gender.** Arabic and Ukrainian second-person forms are gendered; drafts use the masculine generic where it could not be avoided. Spanish avoids gendered adjectives by rephrasing. See each `REVIEW-NOTES.md`.
- **RTL and phone numbers.** In `ar` and `fa`, every "116 111" is wrapped in U+2066/U+2069 (invisible left-to-right isolate) so it does not display as "111 116". The voice-clip pipeline should strip these characters. Phone numbers are Western digits everywhere.
- **Helpline language.** Nummer gegen Kummer answers in German. Whether to add other resources for children who do not speak German is a product decision.
- **Untranslated names:** Nummer gegen Kummer, Take It Down, Instagram, WhatsApp, Safety Buddy.

## Cue regex rules
Lower-cased text, case-insensitive, no look-behind, and they must behave the same in Python `re`, Kotlin (`java.util.regex`) and JavaScript. In practice:
- `\b` only next to ASCII letters (JavaScript's `\b` ignores Cyrillic, Arabic and accented letters). Arabic, Persian and Ukrainian lists use no `\b` at all and rely on multi-word phrases.
- `[0-9]` instead of `\d` (Python's `\d` also matches Arabic-Indic digits).
- Persian allows ZWNJ, space or nothing between prefixes and stems, and accepts Arabic ي/ك. Arabic spells out alef and taa marbuta variants. Kurmanji and Spanish make diacritics optional.

During drafting all patterns were compiled in Python, Node.js and Java, and gave identical results in Python and JavaScript on a small set of sample messages. That is a portability check, not a quality check: none of the lists has been run against the benign test yet.

## Checking

```
python -I localization/check.py
```

It checks that every JSON file parses and has `"draft": true`. Each translated questionnaire and guide must have exactly the English structure, with only text fields different. Guide and opener files must follow the schema above. Texts must keep the phone numbers in Western digits and keep the untranslated names, with no exclamation marks and no final period on buttons. Each `strings_checkin.xml` must have the same names and placeholders as the current English file, with no unescaped apostrophes. Each `cues.json` must have all 16 cue names, patterns that compile in Python and follow the portability rules above, and no patterns that match the empty string.
