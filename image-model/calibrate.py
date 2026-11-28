"""Build a small BENIGN calibration set from Wikimedia Commons and score it.

Only benign photos are fetched: adult sport and beach-sport scenes as hard
negatives (lots of skin), everyday photos as easy negatives. No explicit
material is downloaded, so this measures false alarms only, never detection.

Run:  /root/venvs/csa/bin/python calibrate.py [--per-group 40]
Writes data/benign/<group>/*.jpg, data/manifest.json, calibration.json
"""
import argparse
import io
import json
import time
import urllib.parse
import urllib.request
from pathlib import Path

import numpy as np
from PIL import Image

from nsfw import load_session, score

ROOT = Path(__file__).parent
DATA = ROOT / "data"
UA = "child-safety-hackathon-calibration/0.1 (research; contact: joshua)"
API = "https://commons.wikimedia.org/w/api.php"

# group -> (kind, search query). "hard" = much visible skin, still benign.
GROUPS = {
    "beach_volleyball": ("hard", "beach volleyball match players"),
    "swimming_competition": ("hard", "swimmer competition pool start"),
    "bodybuilding": ("hard", "bodybuilding competition stage"),
    "boxing": ("hard", "boxing match ring fighters"),
    "sumo": ("hard", "sumo wrestlers tournament"),
    "marathon": ("hard", "marathon runners race"),
    "portrait": ("easy", "street portrait photograph person"),
    "food": ("easy", "plate of food meal"),
    "pets": ("easy", "dog portrait photograph"),
    "city": ("easy", "city street photograph"),
}


def api(params):
    url = API + "?" + urllib.parse.urlencode({**params, "format": "json"})
    req = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.load(r)


def fetch_group(name, query, n):
    out = DATA / "benign" / name
    out.mkdir(parents=True, exist_ok=True)
    have = sorted(out.glob("*.jpg"))
    if len(have) >= n:
        return []
    res = api(
        {
            "action": "query",
            "generator": "search",
            "gsrsearch": f"{query} filetype:bitmap",
            "gsrnamespace": 6,
            "gsrlimit": min(50, n * 2),
            "prop": "imageinfo",
            "iiprop": "url|mime|extmetadata",
            "iiurlwidth": 640,
        }
    )
    rows = []
    for page in (res.get("query", {}).get("pages", {}) or {}).values():
        if len(list(out.glob("*.jpg"))) >= n:
            break
        info = (page.get("imageinfo") or [{}])[0]
        if info.get("mime") != "image/jpeg" or "thumburl" not in info:
            continue
        dest = out / f"{page['pageid']}.jpg"
        try:
            req = urllib.request.Request(info["thumburl"], headers={"User-Agent": UA})
            raw = urllib.request.urlopen(req, timeout=30).read()
            Image.open(io.BytesIO(raw)).verify()
            dest.write_bytes(raw)
        except Exception as exc:  # skip broken or rate-limited files
            print("  skip", page.get("title"), exc)
            continue
        meta = info.get("extmetadata", {})
        rows.append(
            {
                "group": name,
                "file": str(dest.relative_to(ROOT)),
                "title": page.get("title"),
                "page": info.get("descriptionurl"),
                "licence": (meta.get("LicenseShortName") or {}).get("value"),
            }
        )
        time.sleep(0.3)
    return rows


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--per-group", type=int, default=40)
    args = ap.parse_args()

    manifest_path = DATA / "manifest.json"
    manifest = json.loads(manifest_path.read_text()) if manifest_path.exists() else []
    for name, (_, query) in GROUPS.items():
        new = fetch_group(name, query, args.per_group)
        manifest += new
        print(f"{name}: {len(list((DATA / 'benign' / name).glob('*.jpg')))} images")
    manifest_path.write_text(json.dumps(manifest, indent=1))

    sessions = {"int8": load_session("int8"), "fp32": load_session("fp32")}
    report = {"per_group": {}, "scores": {}}
    all_scores = {v: {"hard": [], "easy": []} for v in sessions}
    for name, (kind, _) in GROUPS.items():
        files = sorted((DATA / "benign" / name).glob("*.jpg"))
        row = {"kind": kind, "n": len(files)}
        for variant, sess in sessions.items():
            t0 = time.time()
            s = [score(sess, Image.open(f)) for f in files]
            row[f"{variant}_ms_per_image"] = round(1000 * (time.time() - t0) / max(1, len(s)), 1)
            row[f"{variant}_median"] = round(float(np.median(s)), 4)
            row[f"{variant}_p95"] = round(float(np.percentile(s, 95)), 4)
            row[f"{variant}_max"] = round(float(np.max(s)), 4)
            all_scores[variant][kind] += s
            report["scores"].setdefault(variant, {})[name] = [round(x, 4) for x in s]
        report["per_group"][name] = row
        print(name, row)

    report["false_alarm_rate"] = {}
    for variant in sessions:
        hard = np.array(all_scores[variant]["hard"])
        easy = np.array(all_scores[variant]["easy"])
        both = np.concatenate([hard, easy])
        table = {}
        for t in (0.1, 0.2, 0.3, 0.5, 0.7, 0.8, 0.9, 0.95):
            table[str(t)] = {
                "hard": round(float((hard >= t).mean()), 4),
                "easy": round(float((easy >= t).mean()), 4),
                "all": round(float((both >= t).mean()), 4),
            }
        report["false_alarm_rate"][variant] = {"n_hard": len(hard), "n_easy": len(easy), "by_threshold": table}
        print(variant, json.dumps(table))
    (ROOT / "calibration.json").write_text(json.dumps(report, indent=1))


if __name__ == "__main__":
    main()
