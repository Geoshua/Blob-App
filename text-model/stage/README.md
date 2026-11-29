# First10 - stage classifier (ML pipeline)

> **Copied from First10 (`C:\Projects\Protect-sonion\ml`) on 2026-11-29**, scripts and reports only. Paths in this
> file are First10's: here the scripts live in `text-model/stage/`, the model assets in
> `android/app/src/main/assets/model/`, and the test vectors in `android/app/src/test/resources/`.
> The scripts have not been run from this location. How the model is used in Safety Buddy:
> `SPEC-v2.1.md` section 1 and `text-model/fusion.json`.

Multi-label per-message "stage" classifier for blackmail / financial-sextortion scripts, six languages
(de, en, ar, uk, fa, tr). SetFit recipe on `sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2`:
contrastive fine-tuning of the body, then a one-vs-rest logistic-regression head; exported as an int8 ONNX graph
plus a tiny binary head. **Read `reports/eval.md` (especially its limitations section) before quoting results.**

Labels (index = Kotlin enum order): `NEUTRAL, CONTACT_FLATTERY, PLATFORM_SWITCH, IMAGE_REQUEST,
HAS_MATERIAL_CLAIM, THREAT_EXPOSE, PAYMENT_DEMAND, DEADLINE, GENERAL_THREAT`.

## Reproduce (Windows PowerShell, from the repo root)

```powershell
cd ml
python -m venv .venv --system-site-packages        # reuses the global torch
.venv\Scripts\python -m pip install "sentence-transformers>=3,<6"   # pulls transformers; see requirements.txt
$env:PYTHONUTF8 = "1"

.venv\Scripts\python data\generate.py   # grammars -> data\all.jsonl
.venv\Scripts\python split.py           # family split -> data\{train,val,test}.jsonl, data\split_families.json
.venv\Scripts\python train.py           # contrastive body fine-tuning -> work\body  (~10 min on a GTX 1650)
.venv\Scripts\python export.py          # -> app\src\main\assets\model\{model.onnx,vocab.tsv}, work\model_fp32.onnx,
                                        #    app\src\test\resources\tokenizer_vectors.json, reports\tokenizer_info.json
.venv\Scripts\python train_head.py      # int8 embeddings (batch 1) -> head.bin, thresholds.json (+ fp32 / shuffled heads in work\)
.venv\Scripts\python evaluate.py        # -> reports\eval.md, reports\model_vectors.json
```

Delete `work\emb_*.npy` if you re-run `train.py` / `export.py` (embeddings are cached there).

## Files

| path | what |
|---|---|
| `data/grammar_{de,en,ar,uk,fa,tr}.py`, `data/grammar_extra.py` | template grammars: per stage, template families with slot fillers |
| `data/generate.py` | slot filling + augmentation (typos, leetspeak, emoji, dropped punctuation, de/en mixing) + preprocessing |
| `split.py` | 70/15/15 split by template family (family shared across languages) |
| `train.py` | SetFit phase 1, hand-rolled (cosine-similarity loss on sampled pairs, 1 pass over 24k pairs) |
| `export.py` | ONNX opset 17 export with in-graph mean pooling, `quantize_dynamic` int8, `vocab.tsv`, tokenizer vectors |
| `train_head.py` | SetFit phase 2: one-vs-rest logistic regression on int8-graph embeddings, thresholds on val |
| `evaluate.py` | per-language/per-stage metrics, fp32-vs-int8 agreement, label-shuffle check, FPR, regex baseline, latency |
| `common.py` | label order, preprocessing, `head.bin` reader/writer, ONNX embedder |
| `reports/` | `eval.md`, `model_vectors.json`, `tokenizer_info.json`, `limitations.md` |
| `work/` (git-ignored) | fine-tuned body, fp32 ONNX, cached embeddings, reference heads |

## Runtime contract (what the app implements)

1. Preprocess: Unicode NFKC, lower-case, strip U+200B/U+200C/U+200D/U+2060/U+FEFF (`common.preprocess`).
2. Tokenize with the XLM-R style Unigram tokenizer (`vocab.tsv`: `piece<TAB>score`, line index = id;
   `<s>`=0, `<pad>`=1, `</s>`=2, `<unk>`=3, `<mask>`=last), `<s> ... </s>`, truncate to 128 ids.
   `reports/tokenizer_info.json` records the normalizer / pre-tokenizer configuration of `tokenizer.json`.
3. `model.onnx`: `input_ids`, `attention_mask` (int64 `[batch, seq]`) -> `embedding` float32 `[batch, 384]`
   (attention-mask-weighted mean pooling inside the graph, no L2 normalisation, token_type_ids baked in as zeros).
   Run it at **batch 1 without padding**; the head was fitted on exactly that.
4. `head.bin`: little-endian `int32 nLabels(9)`, `int32 dim(384)`, `float32 W[9][384]` row-major, `float32 b[9]`;
   `p[i] = sigmoid(W[i] . embedding + b[i])`.
5. `thresholds.json`: per-label decision thresholds chosen on the validation split.

## Deviations from the brief

See the end of `reports/eval.md` and the hand-back report: no `setfit` package (recipe implemented by hand), no
LLM paraphrase step, head fitted on int8 embeddings, no mDeBERTa baseline, seed counts for slot-less stages.
