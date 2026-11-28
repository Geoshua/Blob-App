"""Evaluate the detector on the persona conversations written by separate agents.

The persona files in eval/personas/ were written by agents that never saw
cues.json or the training phrase bank. Conversations are split in half by a
hash of their id: thresholds are tuned on the DEV half only (--tune) and all
reported numbers come from the TEST half.

Run:  /root/venvs/csa/bin/python evaluate.py --tune     (once)
      /root/venvs/csa/bin/python evaluate.py
Writes eval/scores.json (cached scores) and eval/report.json.
"""
import argparse
import hashlib
import json
from collections import defaultdict
from pathlib import Path

import numpy as np

import detect as D

from private_data import require

ROOT = Path(__file__).parent
MODES = ["rules", "model", "both"]
GRID = [round(x, 2) for x in np.arange(0.30, 0.991, 0.03)]


def load():
    convs = []
    # harmless chats are in this repository; threat and warning-sign chats are private
    files = list((ROOT / "eval" / "personas").glob("*.jsonl")) + list(require("personas").glob("*.jsonl"))
    for f in sorted(files, key=lambda f: f.name):
        for line in f.read_text(encoding="utf-8").splitlines():
            if line.strip():
                c = json.loads(line)
                c["file"] = f.stem
                c["split"] = "dev" if int(hashlib.md5(c["conv_id"].encode()).hexdigest(), 16) % 2 == 0 else "test"
                convs.append(c)
    return convs


def score_all(convs):
    """Max score per threat over all sliding windows, per mode."""
    from encoder import embed

    texts = [m["text"] for c in convs for m in c["messages"] if m["from"] == "other"]
    proba = D.classify(texts, emb=embed(texts, progress=True))
    win = D.config()["window_messages"]
    pos = 0
    for c in convs:
        idx = []
        for m in c["messages"]:
            if m["from"] == "other":
                idx.append(pos)
                pos += 1
            else:
                idx.append(None)
        c["scores"] = {mode: {t: 0.0 for t in D.THREATS} for mode in MODES}
        c["cues"] = set()
        n = len(c["messages"])
        for end in range(1, n + 1):
            lo = max(0, end - win)
            window = c["messages"][lo:end]
            ids = [i for i in idx[lo:end] if i is not None]
            for mode in MODES:
                r = D.detect(window, mode=mode, proba=proba[ids] if ids else None)
                for t in D.THREATS:
                    c["scores"][mode][t] = max(c["scores"][mode][t], r["scores"][t])
                c["cues"] |= set(r["cues"])
        c["cues"] = sorted(c["cues"])
    return convs


def flagged(c, mode, thr):
    over = {t: c["scores"][mode][t] - thr[t] for t in D.THREATS}
    best = max(over, key=over.get)
    return best if over[best] >= 0 else None


def tune(convs, mode, max_benign_rate):
    """Per threat: lowest threshold whose DEV benign false-alarm rate stays under the cap."""
    dev_benign = [c for c in convs if c["split"] == "dev" and c["label"] == "benign"]
    thr = {}
    for t in D.THREATS:
        chosen = 0.99
        for g in GRID:
            rate = np.mean([c["scores"][mode][t] >= g for c in dev_benign])
            if rate <= max_benign_rate:
                chosen = g
                break
        thr[t] = chosen
    return thr


def wilson(k, n, z=1.96):
    if n == 0:
        return [0.0, 0.0]
    p = k / n
    d = 1 + z * z / n
    c = p + z * z / (2 * n)
    h = z * ((p * (1 - p) + z * z / (4 * n)) / n) ** 0.5
    return [round(max(0, (c - h) / d), 3), round(min(1, (c + h) / d), 3)]


def report(convs, mode, thr, split):
    rows = [c for c in convs if c["split"] == split]
    out = {"threshold": thr, "detection": {}, "false_alarm": {}, "confusion": defaultdict(lambda: defaultdict(int))}
    for label in ("sextortion", "blackmail", "grooming"):
        for lang in ("all", "de", "en"):
            sub = [c for c in rows if c["label"] == label and (lang == "all" or c["lang"] == lang)]
            hit = sum(flagged(c, mode, thr) is not None for c in sub)
            right = sum(flagged(c, mode, thr) == label for c in sub)
            out["detection"][f"{label}/{lang}"] = {"n": len(sub), "flagged": hit, "rate": round(hit / len(sub), 3) if sub else None, "ci95": wilson(hit, len(sub)), "right_type": right}
    benign = [c for c in rows if c["label"] == "benign"]
    groups = {"all": benign, "hard_negative": [c for c in benign if c.get("hard_negative")], "plain": [c for c in benign if not c.get("hard_negative")], "de": [c for c in benign if c["lang"] == "de"], "en": [c for c in benign if c["lang"] == "en"]}
    for f in sorted({c["file"] for c in benign}):
        groups[f] = [c for c in benign if c["file"] == f]
    for name, sub in groups.items():
        fa = sum(flagged(c, mode, thr) is not None for c in sub)
        out["false_alarm"][name] = {"n": len(sub), "flagged": fa, "rate": round(fa / len(sub), 3) if sub else None, "ci95": wilson(fa, len(sub))}
    for c in rows:
        out["confusion"][c["label"]][flagged(c, mode, thr) or "none"] += 1
    out["confusion"] = {k: dict(v) for k, v in out["confusion"].items()}
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--tune", action="store_true", help="re-tune thresholds on the dev half and save them")
    ap.add_argument("--max-benign-rate", type=float, default=0.03)
    ap.add_argument("--rescore", action="store_true")
    args = ap.parse_args()

    convs = load()
    cache = ROOT / "eval" / "scores.json"
    if cache.exists() and not args.rescore:
        saved = json.loads(cache.read_text())
        for c in convs:
            c["scores"], c["cues"] = saved[c["conv_id"]]["scores"], saved[c["conv_id"]]["cues"]
    else:
        score_all(convs)
        cache.write_text(json.dumps({c["conv_id"]: {"scores": c["scores"], "cues": c["cues"], "label": c["label"], "split": c["split"], "file": c["file"]} for c in convs}))

    cfg = D.config()
    if args.tune:
        for mode in MODES:
            cfg["threshold"][mode] = tune(convs, mode, args.max_benign_rate)
        cfg["note"] = f"Thresholds tuned on the dev half of the persona set: per threat, the lowest value with at most {args.max_benign_rate:.0%} of benign dev chats above it."
        (ROOT / "thresholds.json").write_text(json.dumps(cfg, indent=2))

    result = {"n_conversations": {s: sum(c["split"] == s for c in convs) for s in ("dev", "test")}, "modes": {}}
    for mode in MODES:
        result["modes"][mode] = {s: report(convs, mode, cfg["threshold"][mode], s) for s in ("dev", "test")}
        t = result["modes"][mode]["test"]
        print(f"\n== {mode}  thresholds {cfg['threshold'][mode]}  (TEST half)")
        for k, v in t["detection"].items():
            if k.endswith("/all"):
                print(f"  detect {k:16s} {v['flagged']}/{v['n']}  {v['rate']}  ci {v['ci95']}  right type {v['right_type']}")
        for k, v in t["false_alarm"].items():
            print(f"  false alarm {k:28s} {v['flagged']}/{v['n']}  {v['rate']}  ci {v['ci95']}")
    (ROOT / "eval" / "report.json").write_text(json.dumps(result, indent=1))

    mode = "both"
    thr = cfg["threshold"][mode]
    print("\nTEST misses and false alarms in mode 'both':")
    for c in convs:
        if c["split"] != "test":
            continue
        f = flagged(c, mode, thr)
        if (c["label"] == "benign") != (f is None):
            print(f"  {c['conv_id']:14s} {c['label']:10s} -> {f}  {c['scores'][mode]}  cues={c['cues']}  [{c.get('persona','')[:60]}]")


if __name__ == "__main__":
    main()
