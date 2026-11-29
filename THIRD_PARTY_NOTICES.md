# Third-party notices

What this repository and the app build on, and under which terms. Licences marked "confirm" were
written from memory of the upstream project and must be checked against its own licence file or
model card before a public release.

## Models

| What | Where it is used | Source | Licence |
|---|---|---|---|
| NSFW image detector (ViT-tiny, 384 px), exported to ONNX | `image-model/model/` | `Marqo/nsfw-image-detection-384` on Hugging Face | Apache-2.0 (stated in `image-model/export_onnx.py`) |
| Multilingual text encoder behind the stage model, and its vocabulary | `android/app/src/main/assets/model/` (`vocab.tsv`, `head.bin`; `model.onnx` is not in the repository) | `intfloat/multilingual-e5-small` on Hugging Face | MIT (confirm) |
| Multilingual sentence encoder used by the first text classifier | `text-model/` (downloaded by the scripts, not stored here) | `sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2` | Apache-2.0 (confirm) |

## Libraries in the app

| What | Licence |
|---|---|
| ONNX Runtime for Android (`com.microsoft.onnxruntime:onnxruntime-android`) | MIT |
| AndroidX Core (`androidx.core:core-ktx`) | Apache-2.0 |
| Kotlin standard library | Apache-2.0 |

Test only: JUnit 4 (EPL-1.0), `org.json:json` (public domain, confirm for the pinned version).

## Design

| What | Where | Licence |
|---|---|---|
| Line icons in the Lucide style (`ic_*.xml`) | `android/app/src/main/res/drawable/` | Lucide is ISC-licensed; the paths were redrawn as Android vector drawables |
| `unslop` design method by Damir Sokolovsky (@heydamir) | The working method behind the "Still water" design system | CC BY 4.0: this credit must stay in any copy or adaptation |
| "Kids Color Palette Ideas", media.io | Starting point for the colour palette | Inspiration only; no material copied |
| Fraunces typeface | The word "Blob" in `design/submission/` images | SIL Open Font License 1.1 |

## Voice

The clips in `android/app/src/main/assets/voice/` were generated with ElevenLabs
(`eleven_multilingual_v2`) by `tools/voice/generate.py`. Whether they may be redistributed, and
whether attribution is required, depends on the ElevenLabs plan they were generated under.
**Not checked: confirm before a public release, or remove the clips.**

## Data

- Calibration photos for the image model are not in this repository. `image-model/data/manifest.json`
  lists each one with its Wikimedia Commons page and licence.
- Third-party text datasets are not in this repository; `DATASETS.md` records their licence position.
- Help services named in the app (Nummer gegen Kummer, krisenchat, Hilfe-Telefon Sexueller
  Missbrauch, JUUUPORT, Take It Down, the police Onlinewache) are independent organisations. They
  are listed as examples of where to get help. None of them is a partner of, or has reviewed, this
  project.
