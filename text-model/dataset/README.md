# Dataset pipeline and category model

Status 2026-11-29: three rounds done, 7,335 chats (67,343 messages): 5,233 train,
1,292 dev, 810 blind test. A category model is trained on them and bundled in the
Android app (`../category.json`; demo flavour on, pilot flavour shadow).

LLM-written chats with two label levels: one **category** per chat and
**signals** per message. Built to replace the template data, which covered one
sextortion script only.

## Steps

| Step | File | What it does |
|---|---|---|
| 1 | `taxonomy.json` | 8 categories, 45 subtypes (coverage only), 26 signals, the rule for choosing a category |
| 2 | `cards.py` | Samples scenario cards: subtype × language × relationship × platform × age × length × register × stage × tone × child reaction. Fixed seed, balanced |
| 3 | `prompts/write_pool.md`, `prompts/write_test.md` | Briefs for the writing agents. The test brief is worded differently and goes to a different model |
| 4 | `build.py merge` | Checks every chat against its card and the taxonomy, finds repeated sentences and near-duplicates, writes text-only batches for labelling |
| 5 | `prompts/label_blind.md` | Brief for the second labeller, who sees only the text |
| 6 | `build.py report` | Agreement between the two labels, review queue, split by scenario card, today's cue rules as baseline |

A card with `with_twin` also gets a harmless twin chat that reuses the loaded
words of the threat chat.

## Run

```
python cards.py                 # pilot/cards/*.json
# one writing agent per pilot/cards/*.json -> pilot/raw/<same name>.jsonl
python build.py merge           # pilot/chats.jsonl, pilot/label_batches/, pilot/merge_report.md
# one labelling agent per pilot/label_batches/*.jsonl -> pilot/labels/<same name>.jsonl
python build.py report          # pilot/report.md, pilot/{train,dev,test}.jsonl, pilot/review_queue.jsonl
python train_category.py        # pilot/model_report.md, pilot/model/finetuned.pt (GPU: about 2.5 h on a GTX 1650)
python export_category.py       # pilot/model/category.onnx (int8, 118 MB), pilot/model/export_report.md
```

Later rounds: `python cards.py r2` / `r3`, then `python build.py merge r2` / `r3`.
Round 3 adds a `context` and an `opening` to every card, so that hundreds of
writers do not drift to the same scenes. `probes.json` holds 42 hand-written
obvious cases: a regression set, never train on it.

## Results on the blind test (810 chats, written by a different model)

| Detector | Threats found | Right category | Harmless chats alerting |
|---|---|---|---|
| Cue rules | 61/392 | n/a | 25/418 |
| Category model, fine-tuned, alert from 0.86 | 370/392 | 342/392 | 58/418 |
| Phone export (int8), phone alert rule (0.98 once or 0.93 twice in a row) | 372/392 | 314/392 | 24/418 |

The harmless chats are hard on purpose: about 40% are twins of threat chats.
The 42 hand-written cases are single blunt messages. Rules: 13 of 38 threats
found. Model at 0.86: 27. Phone alert rule: 18, because one message alone has to
reach 0.98. That is the weak spot of the phone rule.

On Windows set `PYTHONUTF8=1`. The writers were Claude subagents: Sonnet for the
pool, Opus for the test chats and for all second labels. Round 3 has no second
labels.

## Data location

`pilot/` is git-ignored. The chats belong in the private repository
`child-safety-app-data`, like the other threat chats.

## Limits

- All chats are written by language models. Agreement between two models says
  the labels are consistent, not that the chats look like real ones.
- The test chats and the second labels come from the same model family.
- Round 3 (most of the data) carries its writer's labels only.
- The model has never been scored on a real chat.
- No native-speaker review of the German.
