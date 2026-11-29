# Detection components: status as of 2026-11-28

## 1. Scope

The app has two on-device detectors and one response layer:

- **Image detector:** flags possible nudity in photos.
- **Text detector:** flags sextortion, blackmail and grooming warning signs in incoming chat messages.
- **Child-facing phrases:** pre-written sentences the app shows the child after a flag.

Everything is prototype quality, in German and English.

## 2. Image detector

**Model:** Marqo NSFW detector (ViT-tiny, 384 px input, Apache-2.0), exported to ONNX. The full-precision file is 22.5 MB; a compressed 6.3 MB version exists but is not used.

**Calibration:** 329 harmless Wikimedia Commons photos, 170 skin-heavy adult sport and 159 everyday (portraits, food, pets, city).

| Threshold | Sport photos flagged (170) | Everyday photos flagged (159) |
|---|---|---|
| 0.50 (demo) | 9 (5.3%) | 0 |
| 0.90 (product) | 3 (1.8%) | 0 |
| 0.95 | 0 | 0 |

- **False alarms:** seven of the nine flags at 0.50 are sumo wrestlers; the others are a bodybuilder and a beach volleyball player. Swimmers scored around 0.05.
- **Speed:** about 340 ms per image on the development machine's CPU.
- **Model choice:** the compressed model was no faster here and made slightly different calls near the threshold.

**Not measured:**
- Detection rate (no explicit images were used).
- Speed on a phone.
- Results by skin tone.
- Bodybuilding and boxing, which had only 4 and 8 photos.

## 3. Text detector

### 3.1 Design

Two layers score the other party's messages in a sliding window of 12 messages per chat:

1. **Cue lists:** 16 cues with 179 hand-written patterns. All are non-explicit.
2. **Classifier:** a frozen multilingual sentence encoder (`intfloat/multilingual-e5-small`, MIT) with a logistic-regression head over four classes: harmless, sextortion, blackmail, grooming.

The cues are: image reference, share threat, payment demand, demand for more images, deadline, conditional ("or else"), threat of violence, secrecy, age question, alone/monitoring question, platform switch, gift offer, flattery/isolation, push to meet, photo request, pressure.

**How the layers combine**

| Threat | Decision |
|---|---|
| Sextortion | Higher of rule score and classifier score |
| Blackmail | Rule score, or classifier score; the classifier is scaled down when no coercion cue is present |
| Grooming | Cue count only: two different cues from the same contact flag, three or more is strong |

The classifier is excluded from the grooming decision because its grooming score did not separate harmless from risky chats.

### 3.2 Training data (21,378 messages)

| Class | Own phrase bank | ThreatCore | Jigsaw | UCI SMS (ham) | textdetox (non-toxic) |
|---|---|---|---|---|---|
| Harmless | 469 | 2,500 | 1,500 | 4,483 | 4,930 |
| Sextortion | 2,674 | – | – | – | – |
| Blackmail | 1,348 | 2,500 | 387 | – | – |
| Grooming | 587 | – | – | – | – |

- **Phrase bank:** written by hand as templates with slot variations and chat-style noise. It contains no sexual content.
- **Licences:** ThreatCore Apache-2.0, UCI SMS CC BY 4.0, textdetox OpenRAIL++. Jigsaw is CC0 per its dataset card; a Hugging Face mirror was used whose own licence was not checked.
- **Not included:** PAN12 and the Mittweida German set. The PAN12 download returned a 403.
- **Language balance:** German is thin outside the phrase bank; the generic threat data is English only.

Cross-validation on the training data gave 92% accuracy. That figure is optimistic, because the phrase-bank templates repeat across folds.

### 3.3 Evaluation

Five separate agents wrote 330 test chats as personas, without seeing the cue lists or the phrase bank:

| Set | Chats |
|---|---|
| Harmless German teens | 60 |
| Harmless family, coaches, teachers, same-age crushes, sellers | 80 |
| Harmless English teens and heated-but-harmless chats | 70 |
| Sextortion | 35 |
| Blackmail | 35 |
| Grooming warning signs (non-sexual) | 50 |

Of the 210 harmless chats, 131 were written as deliberately tricky. The chats were split in half by a hash of their id: 171 for setting thresholds and 159 held out for reporting. Each threshold was set so that at most 2% of harmless tuning chats exceeded it.

**Results on the 159 held-out chats**

| | Cue lists only | Classifier only | Both |
|---|---|---|---|
| Sextortion found | 9 of 15 | 15 of 15 | 14 of 15 |
| Blackmail found | 5 of 15 | 9 of 15 | 8 of 15 |
| Grooming signs found | 20 of 27 | 5 of 27 | 21 of 27 |
| Harmless chats flagged | 4 of 102 | 9 of 102 | 7 of 102 |

In combined mode:

- **Uncertainty:** the 95% ranges are wide: sextortion 70–99%, blackmail 30–75%, grooming 59–89%, false alarms 3–14%.
- **Plain chats:** none of the 40 plain harmless chats was flagged; all seven false alarms were on tricky ones.
- **False alarms:** four grooming flags (an aunt and an uncle sending birthday money with "our secret", two new same-age gaming friends), two blackmail flags (sibling squabble, gaming trash talk) and one sextortion flag (friends talking about full phone storage).
- **Blackmail misses:** mostly threats without a clear money demand, such as rumours, doxxing and fake police or lawyer messages. Several scored 0.85 against a threshold of 0.87.
- **Threat type:** a flag does not always name the right threat; only 4 of the 8 blackmail detections were labelled blackmail.

### 3.4 Limits

- **Synthetic test data:** the chats were written by language models, not real teenagers or offenders. Expect worse results on real chats.
- **Test blindness:** the first evaluation run printed held-out errors before the cue lists were revised. The revision used only the tuning half, but the held-out half is no longer strictly blind. The first-run numbers are kept in `text-model/eval/report_v0_first_run.json`.
- **Mirrored grooming set:** the English half largely mirrors the German half, so the two languages are not independent samples.
- **Known contacts:** family members trigger the grooming rule. The Android app now has a familiarity layer (`android/.../core/trust/`, spec in `SPEC-app.md` 3.9): the child says whether they know the contact and are fine with the messages, and the app stays quiet about that contact for 1 day, 1 week or 1 month. The detectors are unchanged. Sextortion and blackmail are never silenced; a strong grooming pattern ends a quiet period early. Unit-tested and built into the app; the question in the blob's dialog has not been tried on a phone yet, and the wording is untested with children.
- **On-device packaging:** the encoder is not yet exported for Android, and its size and phone speed are not measured.

## 4. Child-facing phrases

`text-model/child_phrases.json` holds 82 sentences in German and English:

| Group | Purpose |
|---|---|
| Check-in opening | Introduces the app and says only the child sees this |
| Observed | One neutral sentence per cue |
| Questions | Seven closed questions with fixed answers |
| Reassurance | "Not your fault", "not alone" |
| Explanation | Per threat: what the pattern is |
| Steps | Per threat: don't pay, don't delete, screenshot, report, block, tell someone |
| Help | Nummer gegen Kummer, krisenchat, Hilfe-Telefon, JUUUPORT, Take It Down, police |
| Acute | 110, go to an adult, don't go to the meeting alone |
| Parent | Optional note the child chooses to send; carries no chat content |
| Closing | For dismissed and helped cases |

**Rules for the local LLM**
- It never writes text for the child. It receives the threat, the cues and the child's answers, and returns only a list of sentence ids.
- `phrases.py` builds the prompt and discards unknown ids.
- A fixed fallback selection applies when no model is available or its answer is invalid.

**Open points**
- No local LLM has been run against this yet.
- Helpline hours come from earlier research notes and need re-checking before release.
- The wording has not been reviewed by a helpline or a child-protection organisation.

## 5. Files

| Path | Content |
|---|---|
| `image-model/model/nsfw_vit_tiny_384.onnx` | Image model |
| `image-model/thresholds.json` | Image thresholds and their basis |
| `image-model/classify.py` | Classify images |
| `image-model/calibration.json` | Calibration scores |
| `text-model/cues.json` | Cue lists |
| `text-model/rules.py` | Rule scoring |
| `text-model/build_data.py` | Training-set builder (reads the private phrase bank) |
| `text-model/train.py` | Classifier training |
| `text-model/model/head.json` | Classifier weights |
| `text-model/detect.py` | Combined decision |
| `text-model/thresholds.json` | Text thresholds |
| `text-model/evaluate.py` | Evaluation |
| `text-model/eval/personas/` | The 210 harmless test chats |
| `text-model/eval/report.json` | Full results |
| `text-model/child_phrases.json` | Sentences for the child |
| `text-model/phrases.py` | Prompt builder, validation, fallback |
| `text-model/README.md` | Run commands |

Kept in the private repository `Geoshua/child-safety-app-data`: the hand-written phrase bank and the 120 threat and warning-sign test chats. Detection runs without them; rebuilding the training set and re-running the evaluation need them.

Not in the repository (rebuild locally): the downloaded third-party datasets and the built training set under `text-model/data/`, and the calibration photos under `image-model/data/benign/`.

## 6. Next steps

1. Fetch PAN12 and the Mittweida set, then retrain grooming and blackmail.
2. Add the tuning-half persona chats as hard negatives and write a fresh blind test set.
3. Gate the grooming rule on new or unknown contacts: done as the familiarity layer; still to run on a phone and test the wording with teenagers.
4. Export the encoder for Android and measure size and speed on a phone.
5. Run the phrase selection with a local LLM.
6. Have the phrases reviewed by a helpline, and re-check the hours.
7. Test on consented real German teen chat for an honest false-alarm rate.
