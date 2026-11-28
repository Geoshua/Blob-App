"""Combine the rule layer and the classifier into one decision per chat window.

detect(messages, mode) -> {"scores": {threat: 0..1}, "flag": threat or None, "cues": [...]}
messages: recent messages of ONE chat, each {"from": "other"|"child", "text": str}.
Only the other party's messages are scored. Nothing is stored.

Modes: "rules" (cue lists only), "model" (classifier only), "both" (default).
"""
import json
from pathlib import Path

import numpy as np

from rules import score_window

ROOT = Path(__file__).parent
THREATS = ["sextortion", "blackmail", "grooming"]
_head = None
_cfg = None


def config():
    global _cfg
    if _cfg is None:
        _cfg = json.loads((ROOT / "thresholds.json").read_text())
    return _cfg


def _load_head():
    global _head
    if _head is None:
        h = json.loads((ROOT / "model" / "head.json").read_text())
        _head = (np.array(h["weights"], dtype=np.float32), np.array(h["bias"], dtype=np.float32), h["classes"])
    return _head


def classify(texts, emb=None) -> np.ndarray:
    """Class probabilities per message, columns as in head.json 'classes'."""
    if emb is None:
        from encoder import embed

        emb = embed(texts)
    w, b, _ = _load_head()
    z = emb @ w.T + b
    z -= z.max(1, keepdims=True)
    p = np.exp(z)
    return p / p.sum(1, keepdims=True)


def model_scores(proba: np.ndarray) -> dict:
    """Aggregate per-message probabilities over the window.

    Sextortion and blackmail can show in a single message, so the maximum
    counts. Grooming is a pattern: one odd message is not enough, so the
    score is the mean of the two highest messages.
    """
    if len(proba) == 0:
        return {t: 0.0 for t in THREATS}
    _, _, classes = _load_head()
    out = {}
    for t in ("sextortion", "blackmail"):
        out[t] = float(proba[:, classes.index(t)].max())
    g = np.sort(proba[:, classes.index("grooming")])[::-1]
    out["grooming"] = float(g[:2].mean()) if len(g) >= 2 else float(g[0]) * 0.5
    return out


def detect(messages, mode="both", proba=None) -> dict:
    cfg = config()
    other = [m for m in messages if m.get("from") == "other"]
    rule = score_window(messages)
    scores = {t: 0.0 for t in THREATS}
    model = {t: 0.0 for t in THREATS}
    if mode in ("model", "both") and other:
        if proba is None:
            proba = classify([m["text"] for m in other])
        model = model_scores(proba)
    cues = set(rule["cues"])
    coercion_cue = bool(cues & {"threat_violence", "share_threat", "payment_demand", "conditional", "silence", "deadline"})
    for t in THREATS:
        r = rule[t] if mode in ("rules", "both") else 0.0
        m = model[t] if mode in ("model", "both") else 0.0
        if mode != "both":
            scores[t] = max(r, m)
        elif t == "sextortion":
            scores[t] = max(r, m)
        elif t == "blackmail":
            # the classifier alone over-fires on banter and venting, so without
            # any coercion cue in the window its score is scaled down
            scores[t] = max(r, m if coercion_cue else m * cfg["blackmail_no_cue_factor"])
        else:
            # grooming is driven by the cue count. On the dev chats the classifier's
            # grooming score did not separate harmless from risky chats, so it can
            # only strengthen a window that already has two different cues.
            scores[t] = r
            if r >= 0.6 and m >= cfg["grooming_model_support"]:
                scores[t] = min(1.0, r + 0.15)
    flag = None
    best = max(THREATS, key=lambda t: scores[t] - cfg["threshold"][mode][t])
    if scores[best] >= cfg["threshold"][mode][best]:
        flag = best
    return {"scores": {t: round(scores[t], 3) for t in THREATS}, "rule": {t: rule[t] for t in THREATS}, "model": {t: round(model[t], 3) for t in THREATS}, "flag": flag, "cues": rule["cues"]}


if __name__ == "__main__":
    import sys

    msgs = [{"from": "other", "text": t} for t in sys.argv[1:]]
    print(json.dumps(detect(msgs), ensure_ascii=False, indent=1))
