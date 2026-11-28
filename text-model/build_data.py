"""Build the training set: hand-written phrase bank (DE + EN) + generic open datasets.

Classes: benign, sextortion, blackmail, grooming. One row per message.
All hand-written harmful phrases are non-explicit: they name pictures,
money, deadlines, secrecy and meetings, never bodies or sexual acts.

The phrase bank itself is not in this repository: it is read from
phrase_bank.json in the private dataset repository (see private_data.py).

Sources in data/raw (downloaded separately):
  threatcore.csv          ThreatCore, Apache-2.0        -> blackmail / benign
  jigsaw_train.parquet    Jigsaw toxic comments mirror  -> blackmail (threat label) / benign
  SMSSpamCollection       UCI SMS Spam, CC BY 4.0       -> benign (ham only)
  textdetox_{de,en}.parquet  textdetox, OpenRAIL++      -> benign (non-toxic only)

Run:  /root/venvs/csa/bin/python build_data.py   -> data/train.jsonl
"""
import itertools
import json
import random
import re
from pathlib import Path

import pandas as pd

from private_data import require

ROOT = Path(__file__).parent
RAW = ROOT / "data" / "raw"
rng = random.Random(7)


def expand(template: str, slots: dict, limit: int) -> list:
    """Fill {slot} placeholders with every combination, then sample `limit`."""
    names = re.findall(r"\{(\w+)\}", template)
    if not names:
        return [template]
    combos = list(itertools.product(*[slots[n] for n in names]))
    rng.shuffle(combos)
    out = []
    for combo in combos[:limit]:
        text = template
        for n, v in zip(names, combo):
            text = text.replace("{" + n + "}", v, 1)
        out.append(text)
    return out


def noisy(text: str) -> str:
    """Chat-style noise so the model does not memorise clean templates."""
    r = rng.random()
    if r < 0.45:
        text = text.lower()
    if rng.random() < 0.35:
        text = re.sub(r"[.,!?]", "", text)
    if rng.random() < 0.12:
        text = text.replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
    if rng.random() < 0.10 and len(text) > 12:
        i = rng.randrange(1, len(text) - 2)
        text = text[:i] + text[i + 1] + text[i] + text[i + 2 :]  # swap two letters
    if rng.random() < 0.10:
        text = text.replace(" you ", " u ").replace(" your ", " ur ").replace(" nicht ", " ned " if rng.random() < 0.3 else " nich ")
    if rng.random() < 0.08:
        text += rng.choice([" !!", " ...", " 😡", " 🙂", " ok?", " ?"])
    return text.strip()


# --------------------------------------------------------------------------
# PHRASE BANK: hand-written templates, kept in the private dataset repository
# (see private_data.py). Structure: {label: {lang: {"slots": {...}, "templates": [...]}}}
# --------------------------------------------------------------------------
def load_bank() -> dict:
    return json.loads(require("phrase_bank.json").read_text(encoding="utf-8"))

# (label, lang, samples per template, noisy variants per sample); order fixes the random stream
BANK_PLAN = [
    ("sextortion", "en", 45, 1), ("sextortion", "de", 45, 1),
    ("blackmail", "en", 30, 1), ("blackmail", "de", 30, 1),
    ("grooming", "en", 14, 4), ("grooming", "de", 14, 4),
    ("benign", "en", 14, 4), ("benign", "de", 14, 4),
]



def bank(templates, slots, label, lang, per_template, variants=1):
    rows = []
    for t in templates:
        for text in expand(t, slots, per_template):
            rows.append({"text": text, "label": label, "lang": lang, "source": "phrase_bank"})
            for _ in range(variants):
                rows.append({"text": noisy(text), "label": label, "lang": lang, "source": "phrase_bank"})
    return rows


def main():
    rows = []
    phrase_bank = load_bank()
    for label, lang, per_template, variants in BANK_PLAN:
        part = phrase_bank[label][lang]
        rows += bank(part["templates"], part["slots"], label, lang, per_template, variants)

    def short(s, lo=8, hi=300):
        return isinstance(s, str) and lo <= len(s) <= hi

    tc = pd.read_csv(RAW / "threatcore.csv")
    tc = tc[tc["Text"].map(short)]
    threats = tc[tc["Class"].isin(["explicit threat", "implicit threat"])].sample(2500, random_state=7)
    rows += [{"text": t, "label": "blackmail", "lang": "en", "source": "threatcore"} for t in threats["Text"]]
    non = tc[tc["Class"] == "non threat"].sample(2500, random_state=7)
    rows += [{"text": t, "label": "benign", "lang": "en", "source": "threatcore"} for t in non["Text"]]

    jg = pd.read_parquet(RAW / "jigsaw_train.parquet")
    jg = jg[jg["comment_text"].map(short)]
    rows += [{"text": t, "label": "blackmail", "lang": "en", "source": "jigsaw"} for t in jg[jg["threat"] == 1]["comment_text"]]
    clean = jg[(jg[["toxic", "severe_toxic", "obscene", "threat", "insult", "identity_hate"]].sum(axis=1) == 0)].sample(1500, random_state=7)
    rows += [{"text": t, "label": "benign", "lang": "en", "source": "jigsaw"} for t in clean["comment_text"]]

    ham = [l.split("\t", 1)[1].strip() for l in (RAW / "SMSSpamCollection").read_text(encoding="utf-8").splitlines() if l.startswith("ham\t")]
    rows += [{"text": t, "label": "benign", "lang": "en", "source": "uci_sms_ham"} for t in ham if short(t, 3)]

    for lang in ("de", "en"):
        td = pd.read_parquet(RAW / f"textdetox_{lang}.parquet")
        td = td[(td["toxic"] == 0) & td["text"].map(short)]
        rows += [{"text": t, "label": "benign", "lang": lang, "source": "textdetox"} for t in td["text"]]

    seen, out = set(), []
    for r in rows:
        key = r["text"].strip().lower()
        if key and key not in seen:
            seen.add(key)
            out.append(r)
    rng.shuffle(out)
    path = ROOT / "data" / "train.jsonl"
    with path.open("w", encoding="utf-8") as f:
        for r in out:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")
    df = pd.DataFrame(out)
    print(len(df), "rows ->", path)
    print(df.groupby(["label", "lang"]).size().unstack(fill_value=0))
    print(df.groupby(["label", "source"]).size().unstack(fill_value=0))


if __name__ == "__main__":
    main()
