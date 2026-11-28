"""Train the message classifier: frozen multilingual encoder + logistic regression.

Run:  /root/venvs/csa/bin/python train.py
Reads data/train.jsonl, writes
  data/train_emb.npy            cached embeddings
  model/head.json               weights and bias per class (portable to any runtime)
  model/train_report.json       cross-validation numbers

The cross-validation here is on the training distribution (phrase bank +
open datasets) and is therefore optimistic. The persona test set in eval/
is the number to trust.
"""
import json
from pathlib import Path

import numpy as np
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import classification_report
from sklearn.model_selection import StratifiedKFold, cross_val_predict

from encoder import NAME, embed

ROOT = Path(__file__).parent
CLASSES = ["benign", "sextortion", "blackmail", "grooming"]


def main():
    rows = [json.loads(l) for l in (ROOT / "data" / "train.jsonl").read_text(encoding="utf-8").splitlines()]
    texts = [r["text"] for r in rows]
    y = np.array([CLASSES.index(r["label"]) for r in rows])

    cache = ROOT / "data" / "train_emb.npy"
    if cache.exists() and np.load(cache, mmap_mode="r").shape[0] == len(texts):
        X = np.load(cache)
    else:
        X = embed(texts, progress=True)
        np.save(cache, X)

    clf = LogisticRegression(C=8.0, max_iter=2000, class_weight="balanced")
    cv = StratifiedKFold(5, shuffle=True, random_state=7)
    proba = cross_val_predict(clf, X, y, cv=cv, method="predict_proba")
    pred = proba.argmax(1)
    report = classification_report(y, pred, target_names=CLASSES, output_dict=True, zero_division=0)
    print(classification_report(y, pred, target_names=CLASSES, zero_division=0))

    harmful = 1 - proba[:, 0]
    benign_mask = y == 0
    fpr = {str(t): float((harmful[benign_mask] >= t).mean()) for t in (0.5, 0.7, 0.9)}
    print("benign false-alarm rate in CV by threshold on P(any threat):", fpr)

    clf.fit(X, y)
    (ROOT / "model").mkdir(exist_ok=True)
    (ROOT / "model" / "head.json").write_text(
        json.dumps(
            {
                "encoder": NAME,
                "prefix": "query: ",
                "pooling": "mean, L2-normalised",
                "classes": CLASSES,
                "weights": clf.coef_.round(5).tolist(),
                "bias": clf.intercept_.round(5).tolist(),
                "n_train": len(texts),
            }
        )
    )
    (ROOT / "model" / "train_report.json").write_text(json.dumps({"cv": report, "benign_false_alarm_cv": fpr}, indent=1))
    print("saved model/head.json")


if __name__ == "__main__":
    main()
