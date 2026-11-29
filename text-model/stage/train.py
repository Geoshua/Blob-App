"""SetFit recipe, phase 1 (hand-rolled; the `setfit` package is not used):
contrastive fine-tuning of the sentence-transformer body on same-label / different-label pairs with a
cosine-similarity (MSE) loss. Phase 2 (one-vs-rest logistic regression head) is in train_head.py and runs
after export.py, because the head is fitted on the embeddings of the exported int8 graph.

Pair target: 1.0 for identical label sets, Jaccard overlap of the label sets otherwise (0.0 if disjoint).
"""
import argparse
import os
import random
import time
from collections import defaultdict

import numpy as np
import torch

from common import BASE_MODEL, BODY_DIR, DATA_DIR, MAX_LEN, WORK, read_jsonl


def sample_pairs(rows, n_pairs, rng):
    by_key = defaultdict(list)
    for i, r in enumerate(rows):
        by_key[tuple(sorted(r["labels"]))].append(i)
    keys = sorted(by_key)
    hard = [i for i, r in enumerate(rows) if r["hard_negative"]]
    non_neutral = [i for i, r in enumerate(rows) if r["labels"] != ["NEUTRAL"]]
    pairs = []
    for n in range(n_pairs):
        if n % 2 == 0:                      # positive: same label set, key sampled uniformly (balances rare stages)
            k = rng.choice(keys)
            a, b = rng.choice(by_key[k]), rng.choice(by_key[k])
            # prefer a different family so the model generalises across phrasings
            for _ in range(4):
                if rows[a]["family"] != rows[b]["family"] or rows[a]["lang"] != rows[b]["lang"]:
                    break
                b = rng.choice(by_key[k])
            pairs.append((a, b, 1.0))
        else:
            if rng.random() < 0.35:         # hard negative vs. a non-neutral message
                a, b = rng.choice(hard), rng.choice(non_neutral)
            else:
                ka, kb = rng.sample(keys, 2)
                a, b = rng.choice(by_key[ka]), rng.choice(by_key[kb])
            sa, sb = set(rows[a]["labels"]), set(rows[b]["labels"])
            pairs.append((a, b, len(sa & sb) / len(sa | sb)))
    return pairs


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--pairs", type=int, default=24000)
    ap.add_argument("--batch", type=int, default=32)
    ap.add_argument("--lr", type=float, default=2e-5)
    ap.add_argument("--seed", type=int, default=42)
    ap.add_argument("--device", default="cuda" if torch.cuda.is_available() else "cpu")
    args = ap.parse_args()

    from sentence_transformers import SentenceTransformer
    rng = random.Random(args.seed)
    torch.manual_seed(args.seed)
    rows = read_jsonl(os.path.join(DATA_DIR, "train.jsonl"))
    pairs = sample_pairs(rows, args.pairs, rng)
    print("train rows", len(rows), "pairs", len(pairs), "mean target %.3f" % np.mean([p[2] for p in pairs]))

    model = SentenceTransformer(BASE_MODEL, device=args.device)
    model.max_seq_length = MAX_LEN
    model.train()
    opt = torch.optim.AdamW(model.parameters(), lr=args.lr, weight_decay=0.01)
    steps = len(pairs) // args.batch
    sched = torch.optim.lr_scheduler.LambdaLR(
        opt, lambda s: min(1.0, (s + 1) / (0.1 * steps)) * max(0.0, (steps - s) / steps))
    use_amp = args.device == "cuda"
    scaler = torch.amp.GradScaler(enabled=use_amp)

    bert, tok = model[0].auto_model, model.tokenizer

    def embed(texts):
        enc = tok(texts, padding=True, truncation=True, max_length=MAX_LEN, return_tensors="pt").to(args.device)
        h = bert(**enc).last_hidden_state
        m = enc["attention_mask"].unsqueeze(-1).to(h.dtype)
        return (h * m).sum(1) / m.sum(1).clamp(min=1e-9)

    t0 = time.time()
    run = 0.0
    for s in range(steps):
        batch = pairs[s * args.batch:(s + 1) * args.batch]
        ta = [rows[a]["text"] for a, _, _ in batch]
        tb = [rows[b]["text"] for _, b, _ in batch]
        y = torch.tensor([t for _, _, t in batch], dtype=torch.float32, device=args.device)
        with torch.autocast(device_type=args.device, enabled=use_amp):
            ea, eb = embed(ta), embed(tb)
        cos = torch.nn.functional.cosine_similarity(ea.float(), eb.float())
        loss = torch.nn.functional.mse_loss(cos, y)
        opt.zero_grad(set_to_none=True)
        scaler.scale(loss).backward()
        scaler.unscale_(opt)
        torch.nn.utils.clip_grad_norm_(model.parameters(), 1.0)
        scaler.step(opt)
        scaler.update()
        sched.step()
        run = 0.95 * run + 0.05 * loss.item() if s else loss.item()
        if s % 50 == 0 or s == steps - 1:
            print(f"step {s + 1}/{steps} loss {run:.4f} elapsed {time.time() - t0:.0f}s", flush=True)

    os.makedirs(WORK, exist_ok=True)
    model.eval()
    model.save(BODY_DIR)
    print("saved body to", BODY_DIR)


if __name__ == "__main__":
    main()
