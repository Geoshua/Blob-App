"""SetFit recipe, phase 2: one-vs-rest logistic regression head on frozen body embeddings.

The deployed head (head.bin) is fitted on the embeddings produced by the exported **int8** graph, run at
batch size 1 (as the app does; dynamic quantization derives activation ranges per run, so padding/batching
changes int8 outputs slightly). Thresholds are chosen on the validation split only.
Also fits, for the report: an fp32 reference head (fp32 graph embeddings) and a label-shuffled head.
"""
import json
import os

import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import f1_score

from common import (ASSETS, BODY_DIR, DATA_DIR, LABELS, WORK, OnnxEmbedder, label_matrix, read_jsonl, sigmoid,
                    write_head)

SPLITS = ["train", "val", "test"]


def embeddings(kind):
    """kind: 'int8' (assets/model.onnx, batch 1) or 'fp32' (work/model_fp32.onnx, batched)."""
    from transformers import AutoTokenizer
    out, emb = {}, None
    for s in SPLITS:
        cache = os.path.join(WORK, f"emb_{kind}_{s}.npy")
        if not os.path.exists(cache):
            if emb is None:
                tok = AutoTokenizer.from_pretrained(BODY_DIR)
                path = os.path.join(ASSETS, "model.onnx") if kind == "int8" else os.path.join(WORK, "model_fp32.onnx")
                emb = OnnxEmbedder(path, tok)
            texts = [r["text"] for r in read_jsonl(os.path.join(DATA_DIR, f"{s}.jsonl"))]
            np.save(cache, emb.encode(texts, batch_size=1 if kind == "int8" else 32))
            print("embedded", kind, s, len(texts), flush=True)
        out[s] = np.load(cache)
    return out


def fit_ovr(X, Y, C):
    W, b = [], []
    for j in range(Y.shape[1]):
        clf = LogisticRegression(C=C, max_iter=3000)
        clf.fit(X, Y[:, j])
        W.append(clf.coef_[0])
        b.append(clf.intercept_[0])
    return np.array(W, dtype=np.float32), np.array(b, dtype=np.float32)


def probs(X, W, b):
    return sigmoid(X.astype(np.float32) @ W.T + b)


def pick_thresholds(P, Y):
    """Per stage: F1-optimal threshold on validation, never below 0.5; among near-ties (within 0.005 F1)
    take the highest threshold (favours precision). NEUTRAL is fixed at 0.5."""
    th = {}
    grid = np.round(np.arange(0.50, 0.951, 0.01), 2)
    for j, l in enumerate(LABELS):
        if l == "NEUTRAL":
            th[l] = 0.5
            continue
        f1 = np.array([f1_score(Y[:, j], P[:, j] >= t, zero_division=0) for t in grid])
        th[l] = float(grid[np.where(f1 >= f1.max() - 0.005)[0].max()])
    return th


def fit_and_select(E, Y, tag):
    best = None
    for C in (0.1, 1.0, 10.0):
        W, b = fit_ovr(E["train"], Y["train"], C)
        f1 = f1_score(Y["val"], probs(E["val"], W, b) >= 0.5, average="macro", zero_division=0)
        print(f"[{tag}] C={C}: val macro-F1@0.5 = {f1:.4f}")
        if best is None or f1 > best[0]:
            best = (f1, C, W, b)
    _, C, W, b = best
    th = pick_thresholds(probs(E["val"], W, b), Y["val"])
    print(f"[{tag}] chose C={C}; thresholds {th}")
    return W, b, th, C


def main():
    Y = {s: label_matrix(read_jsonl(os.path.join(DATA_DIR, f"{s}.jsonl"))) for s in SPLITS}
    E8 = embeddings("int8")
    E32 = embeddings("fp32")
    print("embedding norm (int8 train) mean %.3f" % np.linalg.norm(E8["train"], axis=1).mean())

    W, b, th, C = fit_and_select(E8, Y, "int8/deployed")
    write_head(os.path.join(ASSETS, "head.bin"), W, b)
    with open(os.path.join(ASSETS, "thresholds.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump({l: th[l] for l in LABELS}, f, indent=1)

    W32, b32, th32, C32 = fit_and_select(E32, Y, "fp32/reference")
    write_head(os.path.join(WORK, "head_fp32.bin"), W32, b32)

    rng = np.random.default_rng(0)
    perm = rng.permutation(len(Y["train"]))
    Ws, bs = fit_ovr(E8["train"], Y["train"][perm], C)
    write_head(os.path.join(WORK, "head_shuffled.bin"), Ws, bs)

    with open(os.path.join(WORK, "head_meta.json"), "w", encoding="utf-8") as f:
        json.dump({"C_int8": C, "C_fp32": C32, "thresholds_fp32": th32, "thresholds_int8": th}, f, indent=1)


if __name__ == "__main__":
    main()
