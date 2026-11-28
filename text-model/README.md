# Text detector: sextortion, blackmail, grooming warning signs

Status 2026-11-28: first working version, German and English. Prototype quality.

## What is here

| File | Purpose |
|---|---|
| `cues.json` | Hand-written cue lists (16 cues, 179 patterns, DE + EN), all non-explicit |
| `rules.py` | Combines cues in a chat window into a rule score per threat |
| `build_data.py` | Builds `data/train.jsonl`: phrase bank (private) + open datasets |
| `private_data.py` | Finds the private dataset repository |
| `encoder.py`, `train.py` | Frozen `intfloat/multilingual-e5-small` + logistic regression, saved as `model/head.json` |
| `detect.py` | Rule layer + classifier, one decision per chat window |
| `thresholds.json` | Thresholds tuned on the dev half of the persona chats |
| `export_parity.py` | Writes the fixtures that keep the Android port of the rule layer equal to `rules.py` |
| `evaluate.py` | Scores the persona chats, writes `eval/report.json` |
| `eval/personas/*.jsonl` | The 210 harmless test chats; the 120 threat and warning-sign chats are private |
| `child_phrases.json` | 82 pre-written sentences for the child (DE + EN) |
| `phrases.py` | Prompt builder for the local LLM, id validation, fixed fallback selection |

## Private data

The hand-written phrase bank and the 120 threat and warning-sign test chats are
not in this repository. They are in the private repository
`Geoshua/child-safety-app-data`. `detect.py` and `phrases.py` run without it;
`build_data.py` and `evaluate.py` need it. Clone it next to this repository or
set `CSA_PRIVATE_DATA` to its path.

## Run

```
PY=/root/venvs/csa/bin/python
$PY build_data.py          # data/train.jsonl (needs data/raw and the private data)
$PY train.py               # about 25 min on this machine
$PY evaluate.py --rescore --tune --max-benign-rate 0.02
$PY detect.py "message one" "message two"
$PY phrases.py sextortion share_threat payment_demand
```

## Training data (21,378 messages)

| Class | Phrase bank (own) | ThreatCore | Jigsaw | UCI SMS ham | textdetox non-toxic |
|---|---|---|---|---|---|
| benign | 469 | 2,500 | 1,500 | 4,483 | 4,930 |
| sextortion | 2,674 | | | | |
| blackmail | 1,348 | 2,500 | 387 | | |
| grooming | 587 | | | | |

No PAN12 or Mittweida data is in this version: the PAN12 download from Zenodo
returned 403 from this machine, and the grooming class is therefore trained on
the warning-sign phrase bank only.

## Results on the held-out half of the persona chats (159 chats)

Thresholds were chosen on the other half (171 chats) so that at most 2% of
harmless chats exceed each threat's threshold.

| | Rules only | Classifier only | Both |
|---|---|---|---|
| Sextortion found | 9/15 | 15/15 | 14/15 |
| Blackmail found | 5/15 | 9/15 | 8/15 |
| Grooming signs found | 20/27 | 5/27 | 21/27 |
| Harmless chats flagged | 4/102 | 9/102 | 7/102 |

## Limits

- The test chats are written by language models playing personas, not by real
  teenagers or real offenders. Real-chat numbers will be worse.
- Each threat has 15 to 27 test chats; the 95% intervals are wide (see report.json).
- The first evaluation run printed test-half errors before the cue lists were
  revised. The revision used only dev-half chats, but the test half is not
  strictly blind any more. `eval/report_v0_first_run.json` holds the first run.
- Family members who give money, ask for a photo and say "our secret" are flagged
  as grooming signs. The app should apply the grooming rule only to contacts that
  are new or not in the address book.
- The local-LLM step is prepared (prompt + validation) but not run against a model.
