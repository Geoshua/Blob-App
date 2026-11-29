# Child-safety app (hackaTUM 2026)

On-device first response for minors facing sextortion, blackmail or grooming
attempts. Prototype.

| Path | Content |
|---|---|
| `FEATURES.md` | What the app does today (current feature spec) |
| `PLAN.md` | Phased implementation plan |
| `SPEC-app.md` | Android app specification |
| `SPEC-v2.md` | Draft: guidance in the blob, voice-over, evidence and report |
| `SPEC-web.md` | Help platform (web) specification |
| `DATASETS.md` | Shortlist of usable datasets |
| `DOCS-detection-summary.md` | Status and measured results of both detectors |
| `research/` | Research reports and dataset catalogues |
| `image-model/` | Nudity detector: ONNX model, thresholds, calibration |
| `android/` | Android app: message capture (notifications, chat screens); see `android/README.md` |
| `text-model/` | Text detector: cue lists, classifier, evaluation, phrases for the child |

Start with `DOCS-detection-summary.md`; run commands are in `text-model/README.md`.

Downloaded third-party datasets and calibration photos are not in this
repository; the scripts rebuild them. The hand-written phrase bank and the
threat test chats are kept in a separate private repository, so that this one
does not publish a collection of blackmail and grooming messages.
