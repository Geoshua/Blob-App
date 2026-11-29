"""70/15/15 split by template family.

A family is (stage key, family name) and is shared by all six languages, so every language version and
every augmentation of one family lands in the same split (stricter than a per-language family split).
Stratified per stage key so each split contains every stage.
"""
import os
import random
from collections import Counter, defaultdict

from common import DATA_DIR, LABELS, read_jsonl, write_jsonl

SEED = 7


def main():
    rows = read_jsonl(os.path.join(DATA_DIR, "all.jsonl"))
    by_stage = defaultdict(set)
    for r in rows:
        by_stage[r["family"].split("/")[0]].add(r["family"])
    rng = random.Random(SEED)
    assign = {}
    # single-family combo stage keys are pooled so that they can be distributed over the splits
    pooled = sorted(f for k, fams in by_stage.items() if len(fams) < 3 for f in fams)
    groups = [sorted(fams) for k, fams in sorted(by_stage.items()) if len(fams) >= 3] + ([pooled] if pooled else [])
    for fams in groups:
        rng.shuffle(fams)
        n = len(fams)
        n_val = max(1, round(0.15 * n))
        n_test = max(1, round(0.15 * n))
        for i, f in enumerate(fams):
            assign[f] = "test" if i < n_test else "val" if i < n_test + n_val else "train"
    out = defaultdict(list)
    for r in rows:
        out[assign[r["family"]]].append(r)
    # drop val/test texts that also occur verbatim in train (cross-family duplicates)
    train_texts = {r["text"] for r in out["train"]}
    dropped = 0
    for s in ("val", "test"):
        keep = [r for r in out[s] if r["text"] not in train_texts]
        dropped += len(out[s]) - len(keep)
        out[s] = keep
    for s in ("train", "val", "test"):
        write_jsonl(os.path.join(DATA_DIR, f"{s}.jsonl"), out[s])
        c = Counter(l for r in out[s] for l in r["labels"])
        fams = sorted({r["family"] for r in out[s]})
        print(s, len(out[s]), "rows,", len(fams), "families", {l[:6]: c[l] for l in LABELS})
        if s != "train":
            print("   ", fams)
    print("dropped verbatim duplicates of train texts from val/test:", dropped)
    with open(os.path.join(DATA_DIR, "split_families.json"), "w", encoding="utf-8") as f:
        import json
        json.dump(assign, f, indent=1, sort_keys=True)


if __name__ == "__main__":
    main()
