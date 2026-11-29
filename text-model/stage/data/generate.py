"""Expand the template grammars into data/all.jsonl (seeded, deterministic).

Each row: text (preprocessed), raw, lang, labels, family ("STAGEKEY/name", shared across languages),
template (index inside the family), hard_negative, aug.
"""
import importlib
import os
import random
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from grammar_extra import EXTRA  # noqa: E402
from common import DATA_DIR, LABELS, LANGS, preprocess, write_jsonl  # noqa: E402

SEED = 13
BIG = [20, 30, 50, 80, 100, 150, 200, 250, 300, 400, 500, 1000]
SMALL = [2, 3, 5, 10, 15, 20]
FILLS_PER_TEMPLATE = 6        # distinct slot fillings sampled per template
AUGS_PER_SEED = 2             # augmented variants per seed sentence

EMOJI = ["😊", "😂", "😭", "😅", "🙄", "😈", "👀", "🔥", "💀", "⏰", "🤔", "😡", "🙏", "❤️", "👍", "😳", "🤡", "💸", "📸", "!!"]
LEET = {"o": "0", "e": "3", "a": "4", "i": "1", "s": "5"}
# small de<->en code-switch dictionaries (word level)
DE2EN = {"geld": "money", "schick": "send", "bild": "pic", "bilder": "pics", "jetzt": "now", "bitte": "please",
         "alles": "everything", "zeit": "time", "freunde": "friends", "schule": "school", "foto": "photo",
         "video": "vid", "zahl": "pay", "sofort": "asap", "eltern": "parents", "heute": "today", "danke": "thx"}
EN2DE = {"money": "geld", "now": "jetzt", "please": "bitte", "everything": "alles", "school": "schule",
         "friends": "freunde", "today": "heute", "pic": "bild", "thanks": "danke", "and": "und", "or": "oder"}


def fill(template, slots, rng):
    def sub(m):
        key = m.group(1)
        v = rng.choice(slots[key])
        if "{n}" in v:
            v = v.replace("{n}", str(rng.choice(SMALL if key == "small" else BIG)))
        return v
    return re.sub(r"\{(\w+)\}", sub, template)


def typo(s, rng):
    idx = [i for i, c in enumerate(s) if c.isalpha()]
    if len(idx) < 4:
        return s
    i = rng.choice(idx[1:-1])
    k = rng.random()
    if k < 0.35 and i + 1 < len(s) and s[i + 1].isalpha():
        return s[:i] + s[i + 1] + s[i] + s[i + 2:]          # swap
    if k < 0.7:
        return s[:i] + s[i + 1:]                            # drop
    return s[:i] + s[i] + s[i:]                             # duplicate


def leet(s, rng):
    words = s.split(" ")
    cand = [i for i, w in enumerate(words) if re.fullmatch(r"[a-zäöüß]{4,}", w) and any(c in LEET for c in w)]
    if not cand:
        return s
    for i in rng.sample(cand, min(len(cand), rng.choice([1, 1, 2]))):
        w = words[i]
        pos = [j for j, c in enumerate(w) if c in LEET]
        for j in rng.sample(pos, min(len(pos), rng.choice([1, 2]))):
            w = w[:j] + LEET[w[j]] + w[j + 1:]
        words[i] = w
    return " ".join(words)


def emoji(s, rng):
    e = rng.choice(EMOJI)
    return f"{s} {e}" if rng.random() < 0.75 else f"{e} {s}"


def nopunct(s, rng):
    return re.sub(r"\s+", " ", re.sub(r"[.,!?؟،:]", "", s)).strip()


def mix(s, lang, rng):
    table = DE2EN if lang == "de" else EN2DE if lang == "en" else None
    if not table:
        return s
    words = s.split(" ")
    cand = [i for i, w in enumerate(words) if w.strip(".,!?") in table]
    if not cand:
        return s
    for i in rng.sample(cand, min(len(cand), 2)):
        core = words[i].strip(".,!?")
        words[i] = words[i].replace(core, table[core])
    return " ".join(words)


def augment(s, lang, rng):
    ops = ["typo", "emoji", "nopunct"]
    if lang in ("de", "en", "tr"):
        ops += ["leet"]
    if lang in ("de", "en"):
        ops += ["mix"]
    chosen = rng.sample(ops, rng.choice([1, 1, 2]))
    out = s
    for op in chosen:
        out = {"typo": typo, "leet": leet, "emoji": emoji, "nopunct": nopunct}[op](out, rng) if op != "mix" \
            else mix(out, lang, rng)
    return out, "+".join(chosen)


def main():
    rng = random.Random(SEED)
    rows, seen = [], set()
    for lang in LANGS:
        g = importlib.import_module(f"grammar_{lang}")
        fam_all = {k: dict(v) for k, v in g.FAM.items()}
        for k, v in EXTRA[lang].items():
            fam_all[k].update(v)
        for stage_key, fams in fam_all.items():
            hard = stage_key == "NEUTRAL_HARD"
            labels = ["NEUTRAL"] if stage_key.startswith("NEUTRAL") else stage_key.split("+")
            assert all(l in LABELS for l in labels), stage_key
            for fam, templates in fams.items():
                for ti, t in enumerate(templates):
                    seeds = {fill(t, g.SLOTS, rng) for _ in range(FILLS_PER_TEMPLATE if "{" in t else 1)}
                    for raw in sorted(seeds):
                        variants = [(raw, "none")]
                        n_aug = AUGS_PER_SEED + (2 if "{" not in t else 0) + (1 if labels == ["NEUTRAL"] else 0)
                        for _ in range(n_aug):
                            variants.append(augment(raw, lang, rng))
                        for v, aug in variants:
                            text = preprocess(v)
                            if (lang, text) in seen:
                                continue
                            seen.add((lang, text))
                            rows.append({"text": text, "raw": v, "lang": lang, "labels": labels,
                                         "family": f"{stage_key}/{fam}", "template": ti,
                                         "hard_negative": hard, "aug": aug})
    write_jsonl(os.path.join(DATA_DIR, "all.jsonl"), rows)
    print("rows", len(rows))
    from collections import Counter
    c = Counter((r["lang"], l) for r in rows for l in r["labels"])
    seeds = Counter((r["lang"], l) for r in rows if r["aug"] == "none" for l in r["labels"])
    for lang in LANGS:
        print(lang, {l[:6]: (seeds[(lang, l)], c[(lang, l)]) for l in LABELS})
    n_neu = sum(r["labels"] == ["NEUTRAL"] for r in rows)
    print("hard-negative share of NEUTRAL: %.3f" % (sum(r["hard_negative"] for r in rows) / n_neu))


if __name__ == "__main__":
    main()
