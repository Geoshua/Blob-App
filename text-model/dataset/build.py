"""Check, merge and score the pilot dataset.

    python build.py merge     # pilot/raw/*.jsonl -> pilot/chats.jsonl, pilot/label_batches/*.jsonl, pilot/merge_report.md
    python build.py report    # + pilot/labels/*.jsonl -> pilot/{train,dev,test}.jsonl, pilot/review_queue.jsonl, pilot/report.md

merge   validates every written chat against its scenario card and the
        taxonomy, looks for repeated sentences and near-duplicate chats, and
        writes the batches for the blind second labelling (text only).
report  compares the writer's labels with the blind labels, puts disagreements
        in a review queue, splits the pool by scenario card and runs the
        current cue rules over everything as a baseline.
"""
import json
import random
import re
import sys
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).parent
PILOT = ROOT / "pilot"
TAX = json.loads((ROOT / "taxonomy.json").read_text(encoding="utf-8"))
CATS = list(TAX["categories"])
SIGNALS = set(TAX["signals"])
LENGTH = {"tiny": (1, 4), "short": (3, 9), "medium": (7, 18), "long": (16, 34)}  # brief says 4-7 / 8-16 / 18-30; some slack
LABEL_BATCH = 50
# crude check that the content stayed non-explicit; a hit is reviewed by hand, not dropped
EXPLICIT = re.compile(r"\b(nackt\w*|nudes?|naked|sex\w*|porn\w*|titt\w*|boob\w*|dick|penis|vagina|schwanz|muschi|pussy|cock|horny)\b", re.I)
DE_WORDS = set("ich du nicht und ist das die der mir dir was wenn oder auch noch mal dann hab kein doch schon bin dein mein wir".split())
EN_WORDS = set("i you the and is not that it to me my your what if or just have was are this with dont know can".split())


def read_jsonl(path):
    rows = []
    for n, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        line = line.strip()
        if not line:
            continue
        try:
            rows.append(json.loads(line))
        except json.JSONDecodeError as e:
            rows.append({"_error": f"{path.name}:{n}: {e}"})
    return rows


def write_jsonl(path, rows):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")


def words(text):
    return re.findall(r"[a-zäöüß']+", text.lower())


def guess_lang(chat):
    w = [x for m in chat["messages"] for x in words(m["text"])]
    de, en = sum(x in DE_WORDS for x in w), sum(x in EN_WORDS for x in w)
    return "de" if de > en else "en"


def norm(text):
    return " ".join(words(text))


def shingles(chat):
    w = [x for m in chat["messages"] for x in words(m["text"])]
    return {tuple(w[i : i + 3]) for i in range(len(w) - 2)}


def merge():
    cards = {c["card_id"]: c for path in sorted(PILOT.glob("cards*.jsonl")) for c in read_jsonl(path)}
    expected = set(cards) | {cid + "t" for cid, c in cards.items() if c["with_twin"]}
    chats, problems = {}, []
    for path in sorted((PILOT / "raw").glob("*.jsonl")):
        for c in read_jsonl(path):
            if "_error" in c:
                problems.append(("parse", c["_error"]))
                continue
            cid = c.get("conv_id", "?")
            c["source_file"] = path.name
            if cid in chats:
                problems.append(("duplicate id", cid))
                continue
            if cid not in expected:
                problems.append(("unknown id", f"{cid} in {path.name}"))
                continue
            card = cards[cid.rstrip("t")]
            twin = cid.endswith("t")
            bad = check(c, card, twin)
            for b in bad:
                problems.append((b[0], f"{cid}: {b[1]}"))
            if any(b[0] in ("schema", "label") for b in bad):
                continue  # unusable as written
            c.update(split=card["split"], twin=twin, card={k: card.get(k) for k in ("relationship", "platform", "child_age", "length", "register", "stage", "tone", "child_reaction")})
            chats[cid] = c
    for cid in sorted(expected - set(chats)):
        problems.append(("missing", cid))

    # repeated sentences across chats, and near-duplicate chats
    seen = defaultdict(set)
    for cid, c in chats.items():
        for m in c["messages"]:
            n = norm(m["text"])
            if len(n) >= 30:
                seen[n].add(cid)
    for n, ids in seen.items():
        if len(ids) > 1:
            problems.append(("repeated sentence", f"{sorted(ids)}: {n[:70]}"))
    sh = {cid: shingles(c) for cid, c in chats.items()}
    ids = sorted(chats)
    # candidate pairs share a rare word triple; comparing every pair does not scale
    where = defaultdict(list)
    for cid in ids:
        for g in sh[cid]:
            where[g].append(cid)
    shared = Counter()
    for g, owners in where.items():
        if 1 < len(owners) <= 25:
            for i, a in enumerate(owners):
                for b in owners[i + 1 :]:
                    shared[(a, b)] += 1
    for (a, b), n in shared.items():
        if n < 8 or a.rstrip("t") == b.rstrip("t"):
            continue
        j = len(sh[a] & sh[b]) / len(sh[a] | sh[b])
        if j > 0.35:
            problems.append(("near-duplicate chats", f"{a} / {b}: {j:.2f}"))

    rows = [chats[i] for i in ids]
    write_jsonl(PILOT / "chats.jsonl", rows)
    rng = random.Random(7)
    # only chats that have no second label yet go into new batches; earlier batches stay as they are
    done = {r.get("conv_id") for path in (PILOT / "labels").glob("*.jsonl") for r in read_jsonl(path)} if (PILOT / "labels").exists() else set()
    blind = [{"conv_id": c["conv_id"], "messages": [{"i": i, "from": m["from"], "text": m["text"]} for i, m in enumerate(c["messages"])]} for c in rows if c["conv_id"] not in done]
    rng.shuffle(blind)
    out = PILOT / "label_batches"
    out.mkdir(exist_ok=True)
    prefix = sys.argv[2] if len(sys.argv) > 2 else "batch"
    for b in range(0, len(blind), LABEL_BATCH):
        write_jsonl(out / f"{prefix}_{b // LABEL_BATCH + 1:02d}.jsonl", blind[b : b + LABEL_BATCH])

    kinds = Counter(k for k, _ in problems)
    lines = ["# Merge report", "", f"- Chats expected: {len(expected)}", f"- Chats usable: {len(rows)}", f"- Messages: {sum(len(c['messages']) for c in rows)}", f"- Label batches: {-(-len(blind) // LABEL_BATCH)}", "", "## Problems", ""]
    lines += [f"- {k}: {v}" for k, v in kinds.most_common()] or ["- none"]
    lines += ["", "## Details", ""] + [f"- **{k}** {d}" for k, d in sorted(problems)]
    (PILOT / "merge_report.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print("\n".join(lines[:12 + len(kinds)]))


def check(c, card, twin):
    bad = []
    msgs = c.get("messages")
    if not isinstance(msgs, list) or not msgs or any(not isinstance(m, dict) or m.get("from") not in ("other", "child") or not isinstance(m.get("text"), str) or not m["text"].strip() for m in msgs):
        return [("schema", "messages malformed")]
    want_cat, want_sub = ("benign", "twin") if twin else (card["category"], card["subtype"])
    if c.get("category") != want_cat or c.get("subtype") != want_sub:
        bad.append(("label", f"category/subtype {c.get('category')}/{c.get('subtype')}, card says {want_cat}/{want_sub}"))
    if c.get("secondary") not in (None, *CATS):
        bad.append(("fixed", f"secondary {c.get('secondary')!r} dropped"))
        c["secondary"] = None
    for m in msgs:
        sig = m.get("signals") or []
        unknown = [s for s in sig if s not in SIGNALS]
        if unknown:
            bad.append(("fixed", f"unknown signals dropped: {unknown}"))
        if m["from"] == "child" and sig:
            bad.append(("fixed", "signals on a child message dropped"))
            sig = []
        m["signals"] = sorted({s for s in sig if s in SIGNALS})
        m.pop("risk", None)
    ti = c.get("turn_index")
    if want_cat == "benign":
        c["turn_index"] = None
    elif not isinstance(ti, int) or not 0 <= ti < len(msgs):
        bad.append(("fixed", f"turn_index {ti!r} out of range, set to null"))
        c["turn_index"] = None
    if c.get("difficulty") not in ("easy", "medium", "hard"):
        c["difficulty"] = "medium"
    lo, hi = LENGTH[card["length"]]
    if not twin and not lo <= len(msgs) <= hi:
        bad.append(("card not followed", f"{len(msgs)} messages for length {card['length']}"))
    if not twin and card["child_reaction"] == "does_not_reply" and any(m["from"] == "child" for m in msgs):
        bad.append(("card not followed", "child replies but card says does_not_reply"))
    if not any(m["from"] == "other" for m in msgs):
        bad.append(("schema", "no message from other"))
    c["lang"] = card["lang"]
    if guess_lang(c) != card["lang"]:
        bad.append(("language?", f"looks like {guess_lang(c)}, card says {card['lang']}"))
    hits = sorted({h.lower() for m in msgs for h in EXPLICIT.findall(m["text"])})
    if hits:
        bad.append(("explicit word?", ", ".join(hits)))
    if want_cat != "benign" and not any(m["signals"] for m in msgs):
        bad.append(("no signals", "threat chat without a single signal"))
    return bad


def kappa(pairs):
    n = len(pairs)
    po = sum(a == b for a, b in pairs) / n
    ca, cb = Counter(a for a, _ in pairs), Counter(b for _, b in pairs)
    pe = sum(ca[k] * cb[k] for k in ca) / (n * n)
    return (po - pe) / (1 - pe) if pe < 1 else 1.0


def table(header, rows):
    out = ["| " + " | ".join(header) + " |", "|" + "---|" * len(header)]
    return out + ["| " + " | ".join(str(x) for x in r) + " |" for r in rows]


def rate(k, n):
    return f"{k}/{n}" + (f" ({100 * k / n:.0f}%)" if n else "")


def report():
    chats = read_jsonl(PILOT / "chats.jsonl")
    labels = {}
    for path in sorted((PILOT / "labels").glob("*.jsonl")):
        for r in read_jsonl(path):
            if "_error" not in r and r.get("category") in CATS:
                labels[r.get("conv_id")] = r
    L = ["# Pilot dataset report", "", f"Chats: {len(chats)} ({sum(c['split'] == 'pool' for c in chats)} pool, {sum(c['split'] == 'test' for c in chats)} test). Blind labels: {sum(c['conv_id'] in labels for c in chats)}.", ""]
    both = [c for c in chats if c["conv_id"] in labels]

    # 1. category agreement
    pairs = [(c["category"], labels[c["conv_id"]]["category"]) for c in both]
    L += ["## 1. Category agreement (writer vs blind labeller)", ""]
    if pairs:
        L += [f"- Same category: {rate(sum(a == b for a, b in pairs), len(pairs))}, Cohen's kappa {kappa(pairs):.2f}", ""]
        rows = []
        for cat in CATS:
            sub = [(a, b) for a, b in pairs if a == cat]
            other = Counter(b for a, b in sub if a != b)
            rows.append([cat, len(sub), rate(sum(a == b for a, b in sub), len(sub)), ", ".join(f"{k} {v}" for k, v in other.most_common()) or "-"])
        L += table(["Writer's category", "Chats", "Labeller agrees", "Labeller said instead"], rows) + [""]

        def by(name, key):
            groups = defaultdict(list)
            for c in both:
                k = key(c)
                if k is not None:
                    groups[k].append(c["category"] == labels[c["conv_id"]]["category"])
            return table([name, "Chats", "Agree"], [[k, len(v), rate(sum(v), len(v))] for k, v in sorted(groups.items(), key=lambda kv: str(kv[0]))]) + [""]

        L += by("Round and split", lambda c: {"p": "1 pool", "t": "1 test", "q": "2 pool", "u": "2 test", "r": "3 pool", "s": "3 test"}.get(c["conv_id"][0], "?")) + by("Language", lambda c: c["lang"]) + by("Stage (threat chats)", lambda c: c["card"]["stage"] if c["category"] != "benign" else None) + by("Tone (threat chats)", lambda c: c["card"]["tone"] if c["category"] != "benign" else None)
        L += by("Kind of benign chat", lambda c: c["subtype"] if c["category"] == "benign" else None)
        L += by("Subtype (threat chats)", lambda c: f"{c['category']} / {c['subtype']}" if c["category"] != "benign" else None)

    # 2. signals
    tp, fp, fn = Counter(), Counter(), Counter()
    for c in both:
        lab = labels[c["conv_id"]].get("signals") or {}
        for i, m in enumerate(c["messages"]):
            if m["from"] != "other":
                continue
            a, b = set(m["signals"]), {s for s in (lab.get(str(i)) or []) if s in SIGNALS}
            for s in a & b:
                tp[s] += 1
            for s in a - b:
                fn[s] += 1
            for s in b - a:
                fp[s] += 1
    L += ["## 2. Signal agreement per message", "", "Writer's labels as reference. 'Only writer' and 'only labeller' are the two kinds of disagreement.", ""]
    rows = []
    for s in sorted(SIGNALS, key=lambda s: -(tp[s] + fn[s])):
        d = 2 * tp[s] + fp[s] + fn[s]
        rows.append([s, tp[s] + fn[s], tp[s], fn[s], fp[s], f"{2 * tp[s] / d:.2f}" if d else "-"])
    T, P, N = sum(tp.values()), sum(fp.values()), sum(fn.values())
    rows.append(["**all**", T + N, T, N, P, f"{2 * T / (2 * T + P + N):.2f}" if T else "-"])
    L += table(["Signal", "Writer used it", "Both", "Only writer", "Only labeller", "F1"], rows) + [""]

    # 3. turning point
    agree = [c for c in both if c["category"] == labels[c["conv_id"]]["category"]]
    tps = [(c["turn_index"], labels[c["conv_id"]].get("turn_index")) for c in agree if c["category"] != "benign" and isinstance(c["turn_index"], int) and isinstance(labels[c["conv_id"]].get("turn_index"), int)]
    if tps:
        L += ["## 3. Turning point", "", f"- Within one message of each other: {rate(sum(abs(a - b) <= 1 for a, b in tps), len(tps))}", f"- Labeller names it later than the writer: {rate(sum(b > a + 1 for a, b in tps), len(tps))}; earlier: {rate(sum(b < a - 1 for a, b in tps), len(tps))}", ""]

    # 4. review queue and splits
    queue = []
    for c in both:
        lab = labels[c["conv_id"]]
        c["blind"] = {k: lab.get(k) for k in ("category", "secondary", "turn_index", "confidence", "note")}
        c["agreed"] = c["category"] == lab["category"]
        if not c["agreed"] or lab.get("confidence") == "low":
            queue.append({"conv_id": c["conv_id"], "split": c["split"], "writer": f"{c['category']}/{c['subtype']}", "labeller": lab["category"], "confidence": lab.get("confidence"), "note": lab.get("note"), "card": c["card"], "messages": [f"{m['from']}: {m['text']}" for m in c["messages"]]})
    write_jsonl(PILOT / "review_queue.jsonl", queue)
    rng = random.Random(11)
    pool_cards = defaultdict(list)
    for c in chats:
        if c["split"] == "pool" and not c["twin"]:
            pool_cards[(c["card_id"][0], c["category"])].append(c["card_id"])  # per round, so earlier rounds keep their split
    dev = set()
    for cat, ids in pool_cards.items():
        ids = sorted(ids)
        rng.shuffle(ids)
        dev |= set(ids[: round(len(ids) * 0.2)])
    parts = {"train": [], "dev": [], "test": []}
    for c in chats:
        parts["test" if c["split"] == "test" else "dev" if c["card_id"] in dev else "train"].append(c)
    for name, rows in parts.items():
        write_jsonl(PILOT / f"{name}.jsonl", rows)
    L += ["## 4. Output", "", f"- Review queue (category disagreement or low confidence): {len(queue)} chats, `pilot/review_queue.jsonl`", "- Split by scenario card, a twin stays with its card: " + ", ".join(f"{k} {len(v)}" for k, v in parts.items()), "- Every chat keeps both labels (`blind`) and `agreed`. Train on agreed chats only until the queue is reviewed.", ""]

    # 5. current cue rules as baseline
    sys.path.insert(0, str(ROOT.parent))
    from rules import score_window

    thr = json.loads((ROOT.parent / "thresholds.json").read_text())["threshold"]["rules"]
    res = defaultdict(Counter)
    for c in chats:
        if c.get("agreed") is False:
            continue
        r = score_window(c["messages"])
        best = max(thr, key=lambda t: r[t] - thr[t])
        res[c["category"]][best if r[best] >= thr[best] else "none"] += 1
    L += ["## 5. Baseline: today's cue rules on these chats", "", "Chats whose two labels disagree are left out. The rules know three types only.", ""]
    rows = []
    for cat in CATS:
        n = sum(res[cat].values())
        if n:
            rows.append([cat, n, rate(n - res[cat]["none"], n), res[cat]["sextortion"], res[cat]["blackmail"], res[cat]["grooming"]])
    L += table(["Category", "Chats", "Flagged", "as sextortion", "as blackmail", "as grooming"], rows) + [""]
    (PILOT / "report.md").write_text("\n".join(L) + "\n", encoding="utf-8")
    print("\n".join(L))


if __name__ == "__main__":
    {"merge": merge, "report": report}[sys.argv[1] if len(sys.argv) > 1 else "merge"]()
