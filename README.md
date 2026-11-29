# Blob (working title)

On-device first response for minors facing sextortion, blackmail or grooming
attempts. Built at hackaTUM 2026. The app itself still shows its earlier name,
"Safety Buddy".

**Status: prototype.** It is not ready for real use.

- Detection was measured on synthetic test chats; real-world results will be lower.
- German and English are the reviewed languages. Arabic, Ukrainian, Persian,
  Kurdish (Kurmanji) and Spanish are unreviewed drafts.
- The documents here contain claims marked "[assumption]", "not verified" or
  "needs confirmation", including legal ones. Treat them as open questions.
- The help services named in the app are examples of where to get help. None
  of them is a partner of this project or has reviewed it.
- No licence has been chosen yet, so no rights to use this code are granted.

| Path | Content |
|---|---|
| `FEATURES.md` | What the app does today (current feature spec) |
| `PLAN.md` | Phased implementation plan |
| `DATASETS.md` | Shortlist of usable datasets |
| `DOCS-detection-summary.md` | Status and measured results of both detectors |
| `THIRD_PARTY_NOTICES.md` | Models, libraries and design sources this project builds on |
| `research/` | Research reports and dataset catalogues |
| `image-model/` | Nudity detector: ONNX model, thresholds, calibration |
| `android/` | Android app; see `android/README.md` |
| `text-model/` | Text detector: cue lists, classifier, evaluation, phrases for the child |
| `localization/` | Draft translations and review notes |
| `tools/` | Voice clip generation |

Start with `DOCS-detection-summary.md`; run commands are in `text-model/README.md`.
Some documents refer to specification files (`SPEC-*.md`) that are not published here.

Downloaded third-party datasets and calibration photos are not in this
repository; the scripts rebuild them. The hand-written phrase bank and the
threat test chats are kept in a separate private repository, so that this one
does not publish a collection of blackmail and grooming messages.
