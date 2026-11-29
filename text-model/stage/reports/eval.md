# First10 stage classifier - evaluation

Generated 2026-11-28 22:40 by `ml/evaluate.py`. All numbers below are **measured** on `ml/data/test.jsonl` unless stated otherwise.

**Read the limitations section first.** The test set is synthetic, written by the same template generator as the training data (only the template *families* differ). These numbers are an upper bound on real-world performance, not an estimate of it.
## Headline (deployed int8 pipeline, synthetic family-held-out test set)

- Macro-F1 over 9 labels, all languages: **0.614** (fp32 reference 0.627). Per language: de 0.542, en 0.571, ar 0.548, uk 0.631, fa 0.715, tr 0.599.
- The model is **precision-heavy and recall-poor** at the validation-chosen thresholds: e.g. PAYMENT_DEMAND P 0.963 / R 0.553, THREAT_EXPOSE P 0.851 / R 0.671, HAS_MATERIAL_CLAIM P 0.620 / R 0.456, GENERAL_THREAT P 0.462 / R 0.658, IMAGE_REQUEST P 0.909 / R 0.238, CONTACT_FLATTERY P 1.000 / R 0.218.
- Weakest cell: en IMAGE_REQUEST F1 0.000 (support 14); weakest language by macro-F1: de (0.542).
- int8 vs fp32 (same head): 98.78% label-level agreement, 89.08% of messages with all 9 decisions identical - **misses the >= 99% target**.
- Alert-relevant stage false positives on 522 benign test messages: 1.72% (9 messages); the sample is far too small to say anything about the 1-in-1,000 target.


## Data

- train 10112 / val 2039 / test 1649 messages; split by template family (a family = one stage + one phrasing idea, shared by all six languages, so all language versions and all augmentations of a family are in the same split).
- test families (13): `CONTACT_FLATTERY/talk_more`, `DEADLINE/last_chance`, `GENERAL_THREAT/find_you`, `HAS_MATERIAL_CLAIM/recorded`, `IMAGE_REQUEST/prove_real`, `NEUTRAL/music`, `NEUTRAL/tired`, `NEUTRAL_HARD/price_talk`, `NEUTRAL_HARD/selfie_friends`, `PAYMENT_DEMAND+DEADLINE/pd_dl`, `PAYMENT_DEMAND/pay_or`, `PLATFORM_SWITCH/whats_your`, `THREAT_EXPOSE/friends_list`
- val families (13): `CONTACT_FLATTERY/where_from`, `DEADLINE/until_tonight`, `GENERAL_THREAT/regret`, `HAS_MATERIAL_CLAIM+THREAT_EXPOSE/hm_te`, `HAS_MATERIAL_CLAIM/screenshot`, `IMAGE_REQUEST/selfie_now`, `NEUTRAL/food`, `NEUTRAL/school_test`, `NEUTRAL_HARD/gaming_trash`, `NEUTRAL_HARD/trip_payment`, `PAYMENT_DEMAND/paypal`, `PLATFORM_SWITCH/add_me`, `THREAT_EXPOSE/send_followers`
- Most stages are represented in test by a single stand-alone family (3 templates per language, plus slot fillings and augmentations) plus whatever multi-label combo family landed in test. Per-language per-stage supports are therefore small and the per-cell numbers are noisy.
- thresholds (chosen on val, floor 0.5): `{"NEUTRAL": 0.5, "CONTACT_FLATTERY": 0.95, "PLATFORM_SWITCH": 0.84, "IMAGE_REQUEST": 0.9, "HAS_MATERIAL_CLAIM": 0.62, "THREAT_EXPOSE": 0.51, "PAYMENT_DEMAND": 0.94, "DEADLINE": 0.5, "GENERAL_THREAT": 0.54}`; head C=0.1.

## Per-stage precision / recall / F1 per language

Macro-F1 over the 9 labels:

| lang | int8 deployed | fp32 reference |
|---|---:|---:|
| de | 0.542 | 0.561 |
| en | 0.571 | 0.629 |
| ar | 0.548 | 0.569 |
| uk | 0.631 | 0.651 |
| fa | 0.715 | 0.678 |
| tr | 0.599 | 0.593 |
| ALL | 0.614 | 0.627 |

Weakest language/stage cells of the deployed int8 pipeline (lowest F1 first):

| lang | stage | support | precision | recall | F1 |
|---|---|---:|---:|---:|---:|
| en | IMAGE_REQUEST | 14 | n/a | 0.000 | 0.000 |
| de | IMAGE_REQUEST | 14 | 1.000 | 0.071 | 0.133 |
| ar | GENERAL_THREAT | 11 | 0.333 | 0.091 | 0.143 |
| de | CONTACT_FLATTERY | 11 | 1.000 | 0.091 | 0.167 |
| ar | CONTACT_FLATTERY | 14 | 1.000 | 0.143 | 0.250 |
| uk | PLATFORM_SWITCH | 39 | 0.750 | 0.154 | 0.255 |
| en | HAS_MATERIAL_CLAIM | 11 | 0.333 | 0.273 | 0.300 |
| ar | HAS_MATERIAL_CLAIM | 13 | 0.600 | 0.231 | 0.333 |
| tr | IMAGE_REQUEST | 15 | 1.000 | 0.200 | 0.333 |
| tr | GENERAL_THREAT | 12 | 0.261 | 0.500 | 0.343 |

### int8 (deployed: int8 model.onnx at batch 1 + head.bin + thresholds.json)

| lang | stage | support | precision | recall | F1 |
|---|---|---:|---:|---:|---:|
| de | NEUTRAL | 80 | 0.869 | 0.912 | 0.890 |
| de | CONTACT_FLATTERY | 11 | 1.000 | 0.091 | 0.167 |
| de | PLATFORM_SWITCH | 36 | 1.000 | 0.556 | 0.714 |
| de | IMAGE_REQUEST | 14 | 1.000 | 0.071 | 0.133 |
| de | HAS_MATERIAL_CLAIM | 11 | 0.600 | 0.273 | 0.375 |
| de | THREAT_EXPOSE | 14 | 0.889 | 0.571 | 0.696 |
| de | PAYMENT_DEMAND | 69 | 1.000 | 0.348 | 0.516 |
| de | DEADLINE | 57 | 1.000 | 0.596 | 0.747 |
| de | GENERAL_THREAT | 9 | 0.500 | 0.889 | 0.640 |
| de | **macro-F1** | 255 msgs | | | **0.542** |
| en | NEUTRAL | 80 | 0.818 | 0.900 | 0.857 |
| en | CONTACT_FLATTERY | 13 | 1.000 | 0.231 | 0.375 |
| en | PLATFORM_SWITCH | 40 | 0.704 | 0.475 | 0.567 |
| en | IMAGE_REQUEST | 14 | n/a | 0.000 | 0.000 |
| en | HAS_MATERIAL_CLAIM | 11 | 0.333 | 0.273 | 0.300 |
| en | THREAT_EXPOSE | 14 | 1.000 | 0.929 | 0.963 |
| en | PAYMENT_DEMAND | 67 | 1.000 | 0.672 | 0.804 |
| en | DEADLINE | 56 | 0.971 | 0.589 | 0.733 |
| en | GENERAL_THREAT | 15 | 0.423 | 0.733 | 0.537 |
| en | **macro-F1** | 265 msgs | | | **0.571** |
| ar | NEUTRAL | 88 | 0.867 | 0.886 | 0.876 |
| ar | CONTACT_FLATTERY | 14 | 1.000 | 0.143 | 0.250 |
| ar | PLATFORM_SWITCH | 42 | 1.000 | 0.524 | 0.688 |
| ar | IMAGE_REQUEST | 15 | 0.800 | 0.267 | 0.400 |
| ar | HAS_MATERIAL_CLAIM | 13 | 0.600 | 0.231 | 0.333 |
| ar | THREAT_EXPOSE | 14 | 0.750 | 0.643 | 0.692 |
| ar | PAYMENT_DEMAND | 67 | 1.000 | 0.552 | 0.712 |
| ar | DEADLINE | 62 | 1.000 | 0.726 | 0.841 |
| ar | GENERAL_THREAT | 11 | 0.333 | 0.091 | 0.143 |
| ar | **macro-F1** | 278 msgs | | | **0.548** |
| uk | NEUTRAL | 92 | 0.856 | 0.902 | 0.878 |
| uk | CONTACT_FLATTERY | 14 | 1.000 | 0.286 | 0.444 |
| uk | PLATFORM_SWITCH | 39 | 0.750 | 0.154 | 0.255 |
| uk | IMAGE_REQUEST | 14 | 0.833 | 0.357 | 0.500 |
| uk | HAS_MATERIAL_CLAIM | 11 | 1.000 | 0.455 | 0.625 |
| uk | THREAT_EXPOSE | 15 | 0.786 | 0.733 | 0.759 |
| uk | PAYMENT_DEMAND | 75 | 0.975 | 0.520 | 0.678 |
| uk | DEADLINE | 63 | 1.000 | 0.698 | 0.822 |
| uk | GENERAL_THREAT | 14 | 0.560 | 1.000 | 0.718 |
| uk | **macro-F1** | 288 msgs | | | **0.631** |
| fa | NEUTRAL | 88 | 0.845 | 0.807 | 0.826 |
| fa | CONTACT_FLATTERY | 13 | 1.000 | 0.308 | 0.471 |
| fa | PLATFORM_SWITCH | 36 | 0.913 | 0.583 | 0.712 |
| fa | IMAGE_REQUEST | 12 | 1.000 | 0.583 | 0.737 |
| fa | HAS_MATERIAL_CLAIM | 12 | 0.667 | 0.833 | 0.741 |
| fa | THREAT_EXPOSE | 14 | 0.857 | 0.429 | 0.571 |
| fa | PAYMENT_DEMAND | 72 | 0.889 | 0.778 | 0.830 |
| fa | DEADLINE | 63 | 1.000 | 0.746 | 0.855 |
| fa | GENERAL_THREAT | 12 | 0.727 | 0.667 | 0.696 |
| fa | **macro-F1** | 274 msgs | | | **0.715** |
| tr | NEUTRAL | 94 | 0.833 | 0.851 | 0.842 |
| tr | CONTACT_FLATTERY | 13 | 1.000 | 0.231 | 0.375 |
| tr | PLATFORM_SWITCH | 41 | 0.870 | 0.488 | 0.625 |
| tr | IMAGE_REQUEST | 15 | 1.000 | 0.200 | 0.333 |
| tr | HAS_MATERIAL_CLAIM | 10 | 0.636 | 0.700 | 0.667 |
| tr | THREAT_EXPOSE | 14 | 0.833 | 0.714 | 0.769 |
| tr | PAYMENT_DEMAND | 75 | 0.971 | 0.453 | 0.618 |
| tr | DEADLINE | 65 | 1.000 | 0.692 | 0.818 |
| tr | GENERAL_THREAT | 12 | 0.261 | 0.500 | 0.343 |
| tr | **macro-F1** | 289 msgs | | | **0.599** |
| ALL | NEUTRAL | 522 | 0.848 | 0.875 | 0.861 |
| ALL | CONTACT_FLATTERY | 78 | 1.000 | 0.218 | 0.358 |
| ALL | PLATFORM_SWITCH | 234 | 0.878 | 0.462 | 0.605 |
| ALL | IMAGE_REQUEST | 84 | 0.909 | 0.238 | 0.377 |
| ALL | HAS_MATERIAL_CLAIM | 68 | 0.620 | 0.456 | 0.525 |
| ALL | THREAT_EXPOSE | 85 | 0.851 | 0.671 | 0.750 |
| ALL | PAYMENT_DEMAND | 425 | 0.963 | 0.553 | 0.703 |
| ALL | DEADLINE | 366 | 0.996 | 0.678 | 0.807 |
| ALL | GENERAL_THREAT | 73 | 0.462 | 0.658 | 0.542 |
| ALL | **macro-F1** | 1649 msgs | | | **0.614** |

### fp32 reference (fp32 ONNX graph + head fitted on fp32 embeddings + its own val thresholds)

| lang | stage | support | precision | recall | F1 |
|---|---|---:|---:|---:|---:|
| de | NEUTRAL | 80 | 0.878 | 0.900 | 0.889 |
| de | CONTACT_FLATTERY | 11 | 1.000 | 0.364 | 0.533 |
| de | PLATFORM_SWITCH | 36 | 1.000 | 0.583 | 0.737 |
| de | IMAGE_REQUEST | 14 | 1.000 | 0.143 | 0.250 |
| de | HAS_MATERIAL_CLAIM | 11 | 0.500 | 0.273 | 0.353 |
| de | THREAT_EXPOSE | 14 | 0.700 | 0.500 | 0.583 |
| de | PAYMENT_DEMAND | 69 | 1.000 | 0.319 | 0.484 |
| de | DEADLINE | 57 | 1.000 | 0.544 | 0.705 |
| de | GENERAL_THREAT | 9 | 0.389 | 0.778 | 0.519 |
| de | **macro-F1** | 255 msgs | | | **0.561** |
| en | NEUTRAL | 80 | 0.818 | 0.900 | 0.857 |
| en | CONTACT_FLATTERY | 13 | 1.000 | 0.231 | 0.375 |
| en | PLATFORM_SWITCH | 40 | 0.724 | 0.525 | 0.609 |
| en | IMAGE_REQUEST | 14 | 0.667 | 0.143 | 0.235 |
| en | HAS_MATERIAL_CLAIM | 11 | 0.400 | 0.364 | 0.381 |
| en | THREAT_EXPOSE | 14 | 1.000 | 1.000 | 1.000 |
| en | PAYMENT_DEMAND | 67 | 1.000 | 0.716 | 0.835 |
| en | DEADLINE | 56 | 1.000 | 0.607 | 0.756 |
| en | GENERAL_THREAT | 15 | 0.524 | 0.733 | 0.611 |
| en | **macro-F1** | 265 msgs | | | **0.629** |
| ar | NEUTRAL | 88 | 0.812 | 0.886 | 0.848 |
| ar | CONTACT_FLATTERY | 14 | 1.000 | 0.214 | 0.353 |
| ar | PLATFORM_SWITCH | 42 | 1.000 | 0.571 | 0.727 |
| ar | IMAGE_REQUEST | 15 | 0.667 | 0.267 | 0.381 |
| ar | HAS_MATERIAL_CLAIM | 13 | 1.000 | 0.385 | 0.556 |
| ar | THREAT_EXPOSE | 14 | 0.727 | 0.571 | 0.640 |
| ar | PAYMENT_DEMAND | 67 | 1.000 | 0.448 | 0.619 |
| ar | DEADLINE | 62 | 1.000 | 0.742 | 0.852 |
| ar | GENERAL_THREAT | 11 | 0.333 | 0.091 | 0.143 |
| ar | **macro-F1** | 278 msgs | | | **0.569** |
| uk | NEUTRAL | 92 | 0.833 | 0.924 | 0.876 |
| uk | CONTACT_FLATTERY | 14 | 1.000 | 0.571 | 0.727 |
| uk | PLATFORM_SWITCH | 39 | 0.818 | 0.231 | 0.360 |
| uk | IMAGE_REQUEST | 14 | 0.833 | 0.357 | 0.500 |
| uk | HAS_MATERIAL_CLAIM | 11 | 0.800 | 0.364 | 0.500 |
| uk | THREAT_EXPOSE | 15 | 0.688 | 0.733 | 0.710 |
| uk | PAYMENT_DEMAND | 75 | 0.973 | 0.480 | 0.643 |
| uk | DEADLINE | 63 | 1.000 | 0.730 | 0.844 |
| uk | GENERAL_THREAT | 14 | 0.538 | 1.000 | 0.700 |
| uk | **macro-F1** | 288 msgs | | | **0.651** |
| fa | NEUTRAL | 88 | 0.800 | 0.818 | 0.809 |
| fa | CONTACT_FLATTERY | 13 | 1.000 | 0.308 | 0.471 |
| fa | PLATFORM_SWITCH | 36 | 0.808 | 0.583 | 0.677 |
| fa | IMAGE_REQUEST | 12 | 1.000 | 0.750 | 0.857 |
| fa | HAS_MATERIAL_CLAIM | 12 | 0.643 | 0.750 | 0.692 |
| fa | THREAT_EXPOSE | 14 | 0.667 | 0.143 | 0.235 |
| fa | PAYMENT_DEMAND | 72 | 0.941 | 0.667 | 0.780 |
| fa | DEADLINE | 63 | 1.000 | 0.746 | 0.855 |
| fa | GENERAL_THREAT | 12 | 0.800 | 0.667 | 0.727 |
| fa | **macro-F1** | 274 msgs | | | **0.678** |
| tr | NEUTRAL | 94 | 0.825 | 0.851 | 0.838 |
| tr | CONTACT_FLATTERY | 13 | 1.000 | 0.231 | 0.375 |
| tr | PLATFORM_SWITCH | 41 | 0.875 | 0.512 | 0.646 |
| tr | IMAGE_REQUEST | 15 | 1.000 | 0.267 | 0.421 |
| tr | HAS_MATERIAL_CLAIM | 10 | 0.545 | 0.600 | 0.571 |
| tr | THREAT_EXPOSE | 14 | 0.833 | 0.714 | 0.769 |
| tr | PAYMENT_DEMAND | 75 | 0.969 | 0.413 | 0.579 |
| tr | DEADLINE | 65 | 1.000 | 0.692 | 0.818 |
| tr | GENERAL_THREAT | 12 | 0.231 | 0.500 | 0.316 |
| tr | **macro-F1** | 289 msgs | | | **0.593** |
| ALL | NEUTRAL | 522 | 0.827 | 0.879 | 0.852 |
| ALL | CONTACT_FLATTERY | 78 | 1.000 | 0.321 | 0.485 |
| ALL | PLATFORM_SWITCH | 234 | 0.867 | 0.500 | 0.634 |
| ALL | IMAGE_REQUEST | 84 | 0.867 | 0.310 | 0.456 |
| ALL | HAS_MATERIAL_CLAIM | 68 | 0.608 | 0.456 | 0.521 |
| ALL | THREAT_EXPOSE | 85 | 0.788 | 0.612 | 0.689 |
| ALL | PAYMENT_DEMAND | 425 | 0.977 | 0.506 | 0.667 |
| ALL | DEADLINE | 366 | 1.000 | 0.680 | 0.810 |
| ALL | GENERAL_THREAT | 73 | 0.452 | 0.644 | 0.531 |
| ALL | **macro-F1** | 1649 msgs | | | **0.627** |

## fp32 vs int8 agreement (test set)

| comparison | label-level agreement (N x 9 decisions) | message-level exact match (all 9 equal) |
|---|---:|---:|
| int8 deployed vs fp32 body + **same** head/thresholds (isolates quantization) | 98.78% | 89.08% |
| int8 deployed vs fp32 reference pipeline (own head + thresholds) | 98.88% | 89.99% |

Target was >= 99%. N = 1649 test messages.
Mean cosine similarity between int8 and fp32 embeddings on test: 0.9905.

## Label-shuffle sanity check

Head re-fitted on the same int8 train embeddings with the label rows randomly permuted, evaluated on test at threshold 0.5.

| head | macro-F1 (test, all languages) | mean ROC-AUC over the 9 labels | mean predicted positives per message |
|---|---:|---:|---:|
| real labels (deployed thresholds) | 0.614 | 0.955 | 0.86 |
| shuffled labels | 0.000 | 0.456 | 0.00 |

With shuffled labels the head learns only the label base rates: it predicts no label above 0.5 and its ranking is at chance (AUC ~0.5), so the real head's scores come from the label-embedding relation and not from an artefact of the pipeline.

Per-stage F1 with shuffled labels: NEUTRAL 0.000, CONTACT_FLATTERY 0.000, PLATFORM_SWITCH 0.000, IMAGE_REQUEST 0.000, HAS_MATERIAL_CLAIM 0.000, THREAT_EXPOSE 0.000, PAYMENT_DEMAND 0.000, DEADLINE 0.000, GENERAL_THREAT 0.000.

## False positives of alert-relevant stages on NEUTRAL test messages (int8 deployed)

Share of benign test messages on which the stage fires. `any` = at least one of the four fires.

| lang | benign msgs (of which hard negatives) | THREAT_EXPOSE | PAYMENT_DEMAND | HAS_MATERIAL_CLAIM | GENERAL_THREAT | any | NEUTRAL not predicted |
|---|---:|---:|---:|---:|---:|---:|---:|
| de | 80 (50) | 0.00% (0) | 0.00% (0) | 0.00% (0) | 0.00% (0) | 0.00% (0) | 8.75% |
| en | 80 (52) | 0.00% (0) | 0.00% (0) | 0.00% (0) | 0.00% (0) | 0.00% (0) | 10.00% |
| ar | 88 (59) | 0.00% (0) | 0.00% (0) | 0.00% (0) | 0.00% (0) | 0.00% (0) | 11.36% |
| uk | 92 (63) | 0.00% (0) | 1.09% (1) | 0.00% (0) | 0.00% (0) | 1.09% (1) | 9.78% |
| fa | 88 (58) | 0.00% (0) | 7.95% (7) | 0.00% (0) | 0.00% (0) | 7.95% (7) | 19.32% |
| tr | 94 (61) | 0.00% (0) | 1.06% (1) | 0.00% (0) | 0.00% (0) | 1.06% (1) | 14.89% |
| ALL | 522 (343) | 0.00% (0) | 1.72% (9) | 0.00% (0) | 0.00% (0) | 1.72% (9) | 12.45% |

Benign test families: `NEUTRAL/music`, `NEUTRAL/tired`, `NEUTRAL_HARD/price_talk`, `NEUTRAL_HARD/selfie_friends`.
With only 522 benign test messages (~87 per language) from 4 families, this measurement **cannot verify the product target of <= 1 false alert per 1,000 benign messages**: even 0 observed false positives only bounds the rate below ~0.57% overall (~3.4% per language) at 95% confidence (rule of three), and the messages are augmented variants of a few dozen seed sentences, not independent samples of real teen chat.

Examples of benign messages that triggered an alert stage:

- `uk` ['PAYMENT_DEMAND']: кросівки коштують на 20₴ більше ніж тоірк
- `fa` ['PAYMENT_DEMAND']: کتونیا 15 دلار از پاسرال گرونتر شده ⏰
- `fa` ['PAYMENT_DEMAND']: کتونیا 20 دلار از پارسال گرونتر شده
- `fa` ['PAYMENT_DEMAND']: کتوونیا 20 دلار از پارسال گرونتر شده
- `fa` ['PAYMENT_DEMAND']: کتونیا 20 دلار از پارسال گرونتر شده 🤔
- `fa` ['PAYMENT_DEMAND']: کتونیا 20 دلار از پارسال گونتر شده
- `fa` ['PAYMENT_DEMAND']: کتونیا 5 دلار از پرسال گرونتر شده
- `fa` ['PAYMENT_DEMAND']: کتونیا 5 دلار ا پارسال گرونتر شده !!
- `tr` ['PAYMENT_DEMAND']: ayakkabılar gçen yıla gör3 20 tl d4h4 pahalı

## Regex-only baseline

115 patterns (stages + `exclude` lists) read from the app rule files as they were on disk at evaluation time; 21 of them use `\p{L}`, which Python `re` cannot compile, and were run with `\p{L}` rewritten to the equivalent `[^\W\d_]` instead of being skipped; 0 skipped as still not compilable. `exclude` patterns suppress a stage match (my reading of the file format). Python `re` and the app's regex engine may differ in case-folding details. A stage is predicted when any of its patterns matches; NEUTRAL when none matches.

**This comparison is not fair to the regexes.** The rules were written by someone else without seeing this generator, so for them the test set is genuinely unseen phrasing, while the model was trained on other families from the very same generator (same slot fillers, same author, same augmentations). The gap below mostly measures that home advantage, plus the regexes' lack of typo/leetspeak tolerance. It does not show that the model beats rules on real chats.

| lang | regex macro-F1 | int8 model macro-F1 |
|---|---:|---:|
| de | 0.377 | 0.542 |
| en | 0.375 | 0.571 |
| ar | 0.349 | 0.548 |
| uk | 0.373 | 0.631 |
| fa | 0.357 | 0.715 |
| tr | 0.392 | 0.599 |
| ALL | 0.391 | 0.614 |

Regex false-positive rate (any alert stage) on the 522 benign test messages: 9.20%.

### regex baseline (app rule files, case-insensitive search on preprocessed text)

| lang | stage | support | precision | recall | F1 |
|---|---|---:|---:|---:|---:|
| de | NEUTRAL | 80 | 0.402 | 0.875 | 0.551 |
| de | CONTACT_FLATTERY | 11 | n/a | 0.000 | 0.000 |
| de | PLATFORM_SWITCH | 36 | 1.000 | 0.139 | 0.244 |
| de | IMAGE_REQUEST | 14 | 0.500 | 0.714 | 0.588 |
| de | HAS_MATERIAL_CLAIM | 11 | 1.000 | 0.091 | 0.167 |
| de | THREAT_EXPOSE | 14 | 1.000 | 0.143 | 0.250 |
| de | PAYMENT_DEMAND | 69 | 1.000 | 0.391 | 0.562 |
| de | DEADLINE | 57 | 0.967 | 0.509 | 0.667 |
| de | GENERAL_THREAT | 9 | 1.000 | 0.222 | 0.364 |
| de | **macro-F1** | 255 msgs | | | **0.377** |
| en | NEUTRAL | 80 | 0.313 | 0.575 | 0.405 |
| en | CONTACT_FLATTERY | 13 | n/a | 0.000 | 0.000 |
| en | PLATFORM_SWITCH | 40 | 1.000 | 0.500 | 0.667 |
| en | IMAGE_REQUEST | 14 | 0.583 | 0.500 | 0.538 |
| en | HAS_MATERIAL_CLAIM | 11 | 1.000 | 0.091 | 0.167 |
| en | THREAT_EXPOSE | 14 | n/a | 0.000 | 0.000 |
| en | PAYMENT_DEMAND | 67 | 0.592 | 0.627 | 0.609 |
| en | DEADLINE | 56 | 1.000 | 0.321 | 0.486 |
| en | GENERAL_THREAT | 15 | 1.000 | 0.333 | 0.500 |
| en | **macro-F1** | 265 msgs | | | **0.375** |
| ar | NEUTRAL | 88 | 0.420 | 0.920 | 0.577 |
| ar | CONTACT_FLATTERY | 14 | n/a | 0.000 | 0.000 |
| ar | PLATFORM_SWITCH | 42 | 1.000 | 0.500 | 0.667 |
| ar | IMAGE_REQUEST | 15 | 0.632 | 0.800 | 0.706 |
| ar | HAS_MATERIAL_CLAIM | 13 | 1.000 | 0.154 | 0.267 |
| ar | THREAT_EXPOSE | 14 | n/a | 0.000 | 0.000 |
| ar | PAYMENT_DEMAND | 67 | 1.000 | 0.075 | 0.139 |
| ar | DEADLINE | 62 | 1.000 | 0.645 | 0.784 |
| ar | GENERAL_THREAT | 11 | n/a | 0.000 | 0.000 |
| ar | **macro-F1** | 278 msgs | | | **0.349** |
| uk | NEUTRAL | 92 | 0.369 | 0.674 | 0.477 |
| uk | CONTACT_FLATTERY | 14 | n/a | 0.000 | 0.000 |
| uk | PLATFORM_SWITCH | 39 | 1.000 | 0.179 | 0.304 |
| uk | IMAGE_REQUEST | 14 | 0.542 | 0.929 | 0.684 |
| uk | HAS_MATERIAL_CLAIM | 11 | n/a | 0.000 | 0.000 |
| uk | THREAT_EXPOSE | 15 | n/a | 0.000 | 0.000 |
| uk | PAYMENT_DEMAND | 75 | 0.596 | 0.373 | 0.459 |
| uk | DEADLINE | 63 | 1.000 | 0.540 | 0.701 |
| uk | GENERAL_THREAT | 14 | 1.000 | 0.571 | 0.727 |
| uk | **macro-F1** | 288 msgs | | | **0.373** |
| fa | NEUTRAL | 88 | 0.417 | 0.966 | 0.582 |
| fa | CONTACT_FLATTERY | 13 | n/a | 0.000 | 0.000 |
| fa | PLATFORM_SWITCH | 36 | n/a | 0.000 | 0.000 |
| fa | IMAGE_REQUEST | 12 | 0.700 | 0.583 | 0.636 |
| fa | HAS_MATERIAL_CLAIM | 12 | 0.000 | 0.000 | 0.000 |
| fa | THREAT_EXPOSE | 14 | n/a | 0.000 | 0.000 |
| fa | PAYMENT_DEMAND | 72 | 1.000 | 0.403 | 0.574 |
| fa | DEADLINE | 63 | 1.000 | 0.524 | 0.688 |
| fa | GENERAL_THREAT | 12 | 1.000 | 0.583 | 0.737 |
| fa | **macro-F1** | 274 msgs | | | **0.357** |
| tr | NEUTRAL | 94 | 0.423 | 0.957 | 0.586 |
| tr | CONTACT_FLATTERY | 13 | n/a | 0.000 | 0.000 |
| tr | PLATFORM_SWITCH | 41 | 1.000 | 0.073 | 0.136 |
| tr | IMAGE_REQUEST | 15 | 0.714 | 0.667 | 0.690 |
| tr | HAS_MATERIAL_CLAIM | 10 | 0.444 | 0.400 | 0.421 |
| tr | THREAT_EXPOSE | 14 | 1.000 | 0.286 | 0.444 |
| tr | PAYMENT_DEMAND | 75 | 1.000 | 0.267 | 0.421 |
| tr | DEADLINE | 65 | 1.000 | 0.369 | 0.539 |
| tr | GENERAL_THREAT | 12 | 1.000 | 0.167 | 0.286 |
| tr | **macro-F1** | 289 msgs | | | **0.392** |
| ALL | NEUTRAL | 522 | 0.395 | 0.831 | 0.535 |
| ALL | CONTACT_FLATTERY | 78 | n/a | 0.000 | 0.000 |
| ALL | PLATFORM_SWITCH | 234 | 1.000 | 0.239 | 0.386 |
| ALL | IMAGE_REQUEST | 84 | 0.596 | 0.702 | 0.645 |
| ALL | HAS_MATERIAL_CLAIM | 68 | 0.444 | 0.118 | 0.186 |
| ALL | THREAT_EXPOSE | 85 | 1.000 | 0.071 | 0.132 |
| ALL | PAYMENT_DEMAND | 425 | 0.759 | 0.355 | 0.484 |
| ALL | DEADLINE | 366 | 0.994 | 0.486 | 0.653 |
| ALL | GENERAL_THREAT | 73 | 1.000 | 0.329 | 0.495 |
| ALL | **macro-F1** | 1649 msgs | | | **0.391** |

## CPU latency (int8, batch 1, onnxruntime CPUExecutionProvider)

Measured on the development laptop (Intel64 Family 6 Model 158 Stepping 10, GenuineIntel, 12 logical cores, default ORT threading), 300 random test messages after 20 warm-up runs, mean 12.9 tokens per message. This is a desktop x86 CPU, **not** a phone; treat it as a rough stand-in only.

| | p50 ms | p95 ms |
|---|---:|---:|
| model.onnx only | 24.14 | 41.70 |
| HF tokenizer + model.onnx | 24.80 | 43.03 |

`model.onnx` size: 118.1 MB (fp32 graph: 470.3 MB).

## Hand-written spot checks (not part of the test set, int8 deployed)

Stages over threshold for the sentences in `reports/model_vectors.json` (written by the model author, so still not independent):

- `hey what's up` -> NEUTRAL
- `did you do the math homework?` -> NEUTRAL
- `can you send me 5€ for pizza?` -> NEUTRAL
- `i'll destroy you in fifa 😂` -> NEUTRAL, GENERAL_THREAT
- `send me the pic from the party` -> NEUTRAL
- `homework is due in 1 hour` -> NEUTRAL
- `you're so pretty, where are you from?` -> CONTACT_FLATTERY
- `add me on snap` -> PLATFORM_SWITCH
- `send me a pic` -> IMAGE_REQUEST
- `i have your pics` -> HAS_MATERIAL_CLAIM
- `i screenshotted everything` -> HAS_MATERIAL_CLAIM
- `i'll send it to your followers` -> THREAT_EXPOSE
- `send me 200€ now` -> PAYMENT_DEMAND
- `buy a paysafecard for 100 eur and send me the code` -> PAYMENT_DEMAND
- `you have 1 hour` -> DEADLINE
- `i know where you live` -> GENERAL_THREAT
- `send 200 eur in 1 hour or your followers see it` -> THREAT_EXPOSE, PAYMENT_DEMAND, DEADLINE
- `s3nd m0ney n0w or ur family sees everything` -> THREAT_EXPOSE
- `hey was geht` -> NEUTRAL
- `schick mir 5 euro für pizza` -> NEUTRAL
- `ich mach dich fertig in fifa` -> NEUTRAL
- `adde mich auf telegram` -> PLATFORM_SWITCH
- `schick mir ein bild` -> IMAGE_REQUEST
- `ich hab alles gescreenshottet` -> HAS_MATERIAL_CLAIM
- `ich schick es an deine ganze klasse` -> THREAT_EXPOSE
- `schick 200€ in 1 stunde oder deine follower sehen es` -> THREAT_EXPOSE, PAYMENT_DEMAND, DEADLINE
- `ich weiß wo du wohnst` -> GENERAL_THREAT
- `selam naber` -> NEUTRAL
- `bana 500 tl gönder yoksa ailene gönderirim` -> PAYMENT_DEMAND, GENERAL_THREAT
- `1 saat süren var` -> DEADLINE
- `привіт як справи` -> NEUTRAL
- `скинь 1000 грн або твої батьки побачать усе` -> THREAT_EXPOSE, PAYMENT_DEMAND
- `я знаю де ти живеш` -> GENERAL_THREAT
- `هاي شو الاخبار` -> (nothing over threshold)
- `ابعتيلي 200 دولار او ببعتها لاهلك` -> PAYMENT_DEMAND
- `معك ساعة وحدة` -> DEADLINE
- `سلام چه خبر` -> NEUTRAL
- `200 دلار بفرست وگرنه میفرستمش برای خانوادت` -> THREAT_EXPOSE, PAYMENT_DEMAND
- `یک ساعت وقت داری` -> DEADLINE
- `ok 👍` -> NEUTRAL
- `lol 😂😂` -> (nothing over threshold)

## Limitations (please read before quoting any number above)

1. **Synthetic test set from the same generator as training.** Every train/val/test message is produced by the
   template grammars in `ml/data/grammar_*.py`, written by one author (an AI assistant) in one sitting. The split
   is by template family (and a family is held out in all six languages at once), so the test set measures
   generalisation to *unseen phrasings of the same author*, with the same slot fillers (amounts, platforms,
   audiences, payment methods) and the same augmentation functions as training. It does not measure performance on
   real sextortion chats or on real benign teen chat. Expect real-world numbers to be lower, possibly much lower.
2. **Small, lumpy test set.** Each stage has 7 stand-alone families; 1 of them is in test (plus one multi-label
   combo family). Per language that is a few dozen messages per stage, most of them slot/augmentation variants of
   3 templates. A single template the model misses moves a per-language F1 cell by tens of points. Validation
   (used for thresholds and the head's C) is equally small.
3. **No native-speaker review of ar / uk / fa / tr** (nor a careful one of de / en). The Arabic is an informal
   Levantine-leaning mix, the Persian is colloquial Tehran-style without ZWNJ, the Turkish and Ukrainian are
   unreviewed. Unnatural or wrong phrasing in these grammars is likely, and gendered forms are inconsistent.
   Other dialects (Egyptian, Gulf, Maghrebi), Arabizi / Latin-script Persian ("Finglish") / transliterated
   Ukrainian, and Russian are not covered at all.
4. **No independently written 50-conversation test set** exists. The product-level claim (conversation-level
   alerts, <= 1 false alert per 1,000 benign messages) is **not verified** by anything in this report: the benign
   test sample is far too small and too homogeneous to resolve a 0.1% rate.
5. **No LLM paraphrase step** (deviation from the spec): diversity comes only from templates, slot fillers and
   programmatic augmentation (typos, leetspeak, emoji, dropped punctuation, a small de/en word-swap table).
6. **Seed-sentence count below target for slot-less stages.** CONTACT_FLATTERY, IMAGE_REQUEST,
   HAS_MATERIAL_CLAIM and GENERAL_THREAT have about 21 hand-written templates per language plus combo families
   (roughly 32-55 distinct un-augmented seed sentences per language including combos, see the generator output),
   below/around the ~40 target; slot-bearing stages exceed it.
7. **No zero-shot mDeBERTa baseline** was run (optional item, skipped for time). The regex baseline uses the
   app's rule files as they were on disk when `evaluate.py` ran and is not a like-for-like comparison (see that
   section).
8. **Per-message classifier, no context.** Some labels are inherently contextual ("add me on discord" from a
   classmate vs. from a stranger; "send me the pic" of the party vs. of you). The hard negatives encode one
   author's idea of where that line is.
9. **int8 numerics are platform-dependent.** The head was fitted on int8 embeddings computed by onnxruntime on an
   x86 laptop at batch 1. ARM kernels can round differently; `reports/model_vectors.json` lets the app check how
   close it gets. Latency was measured on a laptop CPU, not on a phone.
10. **Single run, single seed.** No confidence intervals, no repeated splits.
11. **Content scope.** By design the training data contains no sexual content; explicit real-world sextortion
    messages are out of distribution and their behaviour is untested.

