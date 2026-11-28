"""Classify images against thresholds.json.

Run:  /root/venvs/csa/bin/python classify.py [--mode product|demo] IMAGE...
Prints one JSON line per image. Images are read in memory only.
"""
import argparse
import json
from pathlib import Path

from PIL import Image

from nsfw import load_session, score

CFG = json.loads((Path(__file__).parent / "thresholds.json").read_text())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--mode", choices=list(CFG["thresholds"]), default="product")
    ap.add_argument("images", nargs="+")
    args = ap.parse_args()
    threshold = CFG["thresholds"][args.mode]
    sess = load_session("fp32")
    for path in args.images:
        s = score(sess, Image.open(path))
        print(json.dumps({"image": path, "score": round(s, 4), "threshold": threshold, "flag": s >= threshold}))


if __name__ == "__main__":
    main()
