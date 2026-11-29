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
