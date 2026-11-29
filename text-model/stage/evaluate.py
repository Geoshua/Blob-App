"""Evaluate on the held-out (family-split) test set and write reports/eval.md + reports/model_vectors.json.
Nothing here is tuned on the test split."""
import json
import os
import re
import time

import numpy as np

from common import (ALERT_STAGES, ASSETS, BODY_DIR, DATA_DIR, L2I, LABELS, LANGS, REPORTS, RULES_DIR, WORK,
                    OnnxEmbedder, label_matrix, preprocess, read_head, read_jsonl, sigmoid)


def prf(y, p):
    tp = int(((y == 1) & (p == 1)).sum())
    fp = int(((y == 0) & (p == 1)).sum())
    fn = int(((y == 1) & (p == 0)).sum())
    pr = tp / (tp + fp) if tp + fp else float("nan")
    rc = tp / (tp + fn) if tp + fn else float("nan")
    f1 = 2 * tp / (2 * tp + fp + fn) if 2 * tp + fp + fn else float("nan")
    return pr, rc, f1, tp + fn, tp, fp, fn


def fmt(x):
    return "n/a" if x != x else f"{x:.3f}"


def per_lang_table(rows, Y, P, title):
    out = [f"### {title}", "", "| lang | stage | support | precision | recall | F1 |", "|---|---|---:|---:|---:|---:|"]
    langs = np.array([r["lang"] for r in rows])
    macro = {}
    for lang in LANGS + ["ALL"]:
        m = np.ones(len(rows), bool) if lang == "ALL" else langs == lang
        f1s = []
        for j, l in enumerate(LABELS):
            pr, rc, f1, sup, *_ = prf(Y[m, j], P[m, j])
            f1s.append(f1)
            out.append(f"| {lang} | {l} | {sup} | {fmt(pr)} | {fmt(rc)} | {fmt(f1)} |")
        macro[lang] = float(np.nanmean(f1s))
        out.append(f"| {lang} | **macro-F1** | {int(m.sum())} msgs | | | **{macro[lang]:.3f}** |")
    return out, macro


def predict(E, W, b, th):
    P = sigmoid(E.astype(np.float32) @ W.T + b)
    return (P >= np.array([th[l] for l in LABELS])[None, :]).astype(int), P


def regex_baseline(rows):
    if not all(os.path.exists(os.path.join(RULES_DIR, f"{l}.json")) for l in LANGS):
        return None, "rule files not present at evaluation time"
    rules, excl, skipped, total, translated = {}, {}, 0, 0, 0

    def comp_all(pats):
        nonlocal skipped, total, translated
        comp = []
        for p in pats:
            total += 1
            try:
                comp.append(re.compile(p, re.IGNORECASE))
            except re.error:
                # Python `re` has no Unicode-property letter class; [^\W\d_] is the equivalent Unicode-letter class
                try:
                    comp.append(re.compile(p.replace(r"\p{L}", r"[^\W\d_]"), re.IGNORECASE))
                    translated += 1
                except re.error:
                    skipped += 1
        return comp

    for lang in LANGS:
        d = json.load(open(os.path.join(RULES_DIR, f"{lang}.json"), encoding="utf-8"))
        rules[lang] = {st: comp_all(pats) for st, pats in d.get("stages", {}).items() if st in L2I}
        excl[lang] = {st: comp_all(pats) for st, pats in (d.get("exclude") or {}).items() if st in L2I}
    P = np.zeros((len(rows), len(LABELS)), dtype=int)
    for i, r in enumerate(rows):
        for stage, comp in rules[r["lang"]].items():
            if any(c.search(r["text"]) for c in comp) and not any(
                    c.search(r["text"]) for c in excl[r["lang"]].get(stage, [])):
                P[i, L2I[stage]] = 1
        P[i, 0] = 1 if P[i, 1:].sum() == 0 else 0
    return P, (f"{total} patterns (stages + `exclude` lists) read from the app rule files as they were on disk at "
               rf"evaluation time; {translated} of them use `\p{{L}}`, which Python `re` cannot compile, and were run "
               rf"with `\p{{L}}` rewritten to the equivalent `[^\W\d_]` instead of being skipped; {skipped} "
               "skipped as still not compilable. `exclude` patterns suppress a stage match (my reading of the file "
               "format). Python `re` and the app's regex engine may differ in case-folding details")


def main():
    from transformers import AutoTokenizer
    rows = read_jsonl(os.path.join(DATA_DIR, "test.jsonl"))
    Y = label_matrix(rows)
    E8 = np.load(os.path.join(WORK, "emb_int8_test.npy"))
    E32 = np.load(os.path.join(WORK, "emb_fp32_test.npy"))
    W, b = read_head(os.path.join(ASSETS, "head.bin"))
    th = json.load(open(os.path.join(ASSETS, "thresholds.json")))
    W32, b32 = read_head(os.path.join(WORK, "head_fp32.bin"))
    meta = json.load(open(os.path.join(WORK, "head_meta.json")))
    Ws, bs = read_head(os.path.join(WORK, "head_shuffled.bin"))

    P8, prob8 = predict(E8, W, b, th)                       # deployed pipeline
    P32same, _ = predict(E32, W, b, th)                     # fp32 body + deployed head (isolates quantization)
    P32, _ = predict(E32, W32, b32, meta["thresholds_fp32"])  # pure fp32 reference pipeline
    Psh, prob_sh = predict(E8, Ws, bs, {l: 0.5 for l in LABELS})
    from sklearn.metrics import roc_auc_score
    auc_real = float(np.mean([roc_auc_score(Y[:, j], prob8[:, j]) for j in range(len(LABELS))]))
    auc_sh = float(np.mean([roc_auc_score(Y[:, j], prob_sh[:, j]) for j in range(len(LABELS))]))

    md = ["# First10 stage classifier - evaluation", "",
          f"Generated {time.strftime('%Y-%m-%d %H:%M')} by `ml/evaluate.py`. All numbers below are **measured** on "
          "`ml/data/test.jsonl` unless stated otherwise.", "",
          "**Read the limitations section first.** The test set is synthetic, written by the same template "
          "generator as the training data (only the template *families* differ). These numbers are an upper bound "
          "on real-world performance, not an estimate of it.", ""]

    train_rows = read_jsonl(os.path.join(DATA_DIR, "train.jsonl"))
    val_rows = read_jsonl(os.path.join(DATA_DIR, "val.jsonl"))
    md += ["## Data", "",
           f"- train {len(train_rows)} / val {len(val_rows)} / test {len(rows)} messages; split by template family "
           "(a family = one stage + one phrasing idea, shared by all six languages, so all language versions and "
           "all augmentations of a family are in the same split).",
           f"- test families ({len({r['family'] for r in rows})}): " + ", ".join(f"`{f}`" for f in sorted({r['family'] for r in rows})),
           f"- val families ({len({r['family'] for r in val_rows})}): " + ", ".join(f"`{f}`" for f in sorted({r['family'] for r in val_rows})),
           "- Most stages are represented in test by a single stand-alone family (3 templates per language, plus "
           "slot fillings and augmentations) plus whatever multi-label combo family landed in test. Per-language "
           "per-stage supports are therefore small and the per-cell numbers are noisy.",
           f"- thresholds (chosen on val, floor 0.5): `{json.dumps(th)}`; head C={meta['C_int8']}.", ""]

    md += ["## Per-stage precision / recall / F1 per language", ""]
    t8, macro8 = per_lang_table(rows, Y, P8, "int8 (deployed: int8 model.onnx at batch 1 + head.bin + thresholds.json)")
    t32, macro32 = per_lang_table(rows, Y, P32, "fp32 reference (fp32 ONNX graph + head fitted on fp32 embeddings + its own val thresholds)")
    md += ["Macro-F1 over the 9 labels:", "", "| lang | int8 deployed | fp32 reference |", "|---|---:|---:|"]
    md += [f"| {l} | {macro8[l]:.3f} | {macro32[l]:.3f} |" for l in LANGS + ["ALL"]]
    weakest = []
    langs = np.array([r["lang"] for r in rows])
    for lang in LANGS:
        for j, l in enumerate(LABELS):
            pr, rc, f1, sup, *_ = prf(Y[langs == lang, j], P8[langs == lang, j])
            if sup:
                weakest.append((f1, lang, l, pr, rc, sup))
    weakest.sort()
    md += ["", "Weakest language/stage cells of the deployed int8 pipeline (lowest F1 first):", "",
           "| lang | stage | support | precision | recall | F1 |", "|---|---|---:|---:|---:|---:|"]
    md += [f"| {lang} | {l} | {sup} | {fmt(pr)} | {fmt(rc)} | {fmt(f1)} |" for f1, lang, l, pr, rc, sup in weakest[:10]]
    md += [""] + t8 + [""] + t32 + [""]

    agree_l = (P8 == P32same).mean() * 100
    agree_m = (P8 == P32same).all(1).mean() * 100
    al = [L2I[x] for x in ALERT_STAGES]
    neu0 = Y[:, 0] == 1
    head = ["## Headline (deployed int8 pipeline, synthetic family-held-out test set)", "",
            f"- Macro-F1 over 9 labels, all languages: **{macro8['ALL']:.3f}** (fp32 reference {macro32['ALL']:.3f}). "
            "Per language: " + ", ".join(f"{l} {macro8[l]:.3f}" for l in LANGS) + ".",
            "- The model is **precision-heavy and recall-poor** at the validation-chosen thresholds: e.g. "
            + ", ".join(f"{LABELS[j]} P {fmt(prf(Y[:, j], P8[:, j])[0])} / R {fmt(prf(Y[:, j], P8[:, j])[1])}"
                        for j in (L2I['PAYMENT_DEMAND'], L2I['THREAT_EXPOSE'], L2I['HAS_MATERIAL_CLAIM'],
                                  L2I['GENERAL_THREAT'], L2I['IMAGE_REQUEST'], L2I['CONTACT_FLATTERY'])) + ".",
            f"- Weakest cell: {weakest[0][1]} {weakest[0][2]} F1 {fmt(weakest[0][0])} (support {weakest[0][5]}); "
            f"weakest language by macro-F1: {min(LANGS, key=lambda l: macro8[l])} ({min(macro8[l] for l in LANGS):.3f}).",
            f"- int8 vs fp32 (same head): {agree_l:.2f}% label-level agreement, {agree_m:.2f}% of messages with all "
            f"9 decisions identical - **{'meets' if agree_l >= 99 else 'misses'} the >= 99% target**.",
            f"- Alert-relevant stage false positives on {int(neu0.sum())} benign test messages: "
            f"{P8[neu0][:, al].any(1).mean() * 100:.2f}% ({int(P8[neu0][:, al].any(1).sum())} messages); "
            "the sample is far too small to say anything about the 1-in-1,000 target.", ""]
    md[5:5] = head
    md += ["## fp32 vs int8 agreement (test set)", "",
           "| comparison | label-level agreement (N x 9 decisions) | message-level exact match (all 9 equal) |",
           "|---|---:|---:|",
           f"| int8 deployed vs fp32 body + **same** head/thresholds (isolates quantization) | {(P8 == P32same).mean() * 100:.2f}% | {(P8 == P32same).all(1).mean() * 100:.2f}% |",
           f"| int8 deployed vs fp32 reference pipeline (own head + thresholds) | {(P8 == P32).mean() * 100:.2f}% | {(P8 == P32).all(1).mean() * 100:.2f}% |",
           "", f"Target was >= 99%. N = {len(rows)} test messages.",
           "Mean cosine similarity between int8 and fp32 embeddings on test: "
           f"{float(np.mean((E8 * E32).sum(1) / (np.linalg.norm(E8, axis=1) * np.linalg.norm(E32, axis=1)))):.4f}.", ""]

    f1_real = np.nanmean([prf(Y[:, j], P8[:, j])[2] for j in range(len(LABELS))])
    f1_sh = np.nanmean([np.nan_to_num(prf(Y[:, j], Psh[:, j])[2]) for j in range(len(LABELS))])
    md += ["## Label-shuffle sanity check", "",
           "Head re-fitted on the same int8 train embeddings with the label rows randomly permuted, evaluated on "
           "test at threshold 0.5.", "",
           "| head | macro-F1 (test, all languages) | mean ROC-AUC over the 9 labels | mean predicted positives per message |",
           "|---|---:|---:|---:|",
           f"| real labels (deployed thresholds) | {f1_real:.3f} | {auc_real:.3f} | {P8.sum(1).mean():.2f} |",
           f"| shuffled labels | {f1_sh:.3f} | {auc_sh:.3f} | {Psh.sum(1).mean():.2f} |", "",
           "With shuffled labels the head learns only the label base rates: it predicts no label above 0.5 and its "
           "ranking is at chance (AUC ~0.5), so the real head's scores come from the label-embedding relation and "
           "not from an artefact of the pipeline.", "",
           "Per-stage F1 with shuffled labels: " + ", ".join(
               f"{l} {fmt(np.nan_to_num(prf(Y[:, j], Psh[:, j])[2]))}" for j, l in enumerate(LABELS)) + ".", ""]

    md += ["## False positives of alert-relevant stages on NEUTRAL test messages (int8 deployed)", "",
           "Share of benign test messages on which the stage fires. `any` = at least one of the four fires.", "",
           "| lang | benign msgs (of which hard negatives) | " + " | ".join(ALERT_STAGES) + " | any | NEUTRAL not predicted |",
           "|---|---:|" + "---:|" * (len(ALERT_STAGES) + 2)]
    neu = Y[:, 0] == 1
    hardm = np.array([r["hard_negative"] for r in rows])
    aidx = [L2I[s] for s in ALERT_STAGES]
    for lang in LANGS + ["ALL"]:
        m = neu & ((langs == lang) if lang != "ALL" else True)
        n = int(m.sum())
        cells = [f"{P8[m, j].mean() * 100:.2f}% ({int(P8[m, j].sum())})" for j in aidx]
        anyfp = P8[m][:, aidx].any(1)
        md.append(f"| {lang} | {n} ({int((m & hardm).sum())}) | " + " | ".join(cells) +
                  f" | {anyfp.mean() * 100:.2f}% ({int(anyfp.sum())}) | {(1 - P8[m, 0].mean()) * 100:.2f}% |")
    n_all = int(neu.sum())
    fams = sorted({r["family"] for r, k in zip(rows, neu) if k})
    md += ["", f"Benign test families: {', '.join('`' + f + '`' for f in fams)}.",
           f"With only {n_all} benign test messages (~{n_all // 6} per language) from {len(fams)} families, this "
           f"measurement **cannot verify the product target of <= 1 false alert per 1,000 benign messages**: even "
           f"0 observed false positives only bounds the rate below ~{3 / n_all * 100:.2f}% overall "
           f"(~{3 / (n_all / 6) * 100:.1f}% per language) at 95% confidence (rule of three), and the messages are "
           "augmented variants of a few dozen seed sentences, not independent samples of real teen chat.", ""]
    fp_rows = [(r, [LABELS[j] for j in aidx if P8[i, j]]) for i, r in enumerate(rows) if neu[i] and P8[i, aidx].any()]
    if fp_rows:
        md += ["Examples of benign messages that triggered an alert stage:", ""]
        md += [f"- `{r['lang']}` {fired}: {r['text']}" for r, fired in fp_rows[:12]] + [""]

    md += ["## Regex-only baseline", ""]
    Pre, note = regex_baseline(rows)
    if Pre is None:
        md += [f"Skipped: {note} (`app/src/main/assets/rules/{{de,en,ar,uk,fa,tr}}.json`).", ""]
    else:
        tre, macrore = per_lang_table(rows, Y, Pre, "regex baseline (app rule files, case-insensitive search on preprocessed text)")
        m = neu
        md += [f"{note}. A stage is predicted when any of its patterns matches; NEUTRAL when none matches.", "",
               "**This comparison is not fair to the regexes.** The rules were written by someone else without "
               "seeing this generator, so for them the test set is genuinely unseen phrasing, while the model was "
               "trained on other families from the very same generator (same slot fillers, same author, same "
               "augmentations). The gap below mostly measures that home advantage, plus the regexes' lack of "
               "typo/leetspeak tolerance. It does not show that the model beats rules on real chats.", "",
               "| lang | regex macro-F1 | int8 model macro-F1 |", "|---|---:|---:|"]
        md += [f"| {l} | {macrore[l]:.3f} | {macro8[l]:.3f} |" for l in LANGS + ["ALL"]]
        md += ["", f"Regex false-positive rate (any alert stage) on the {n_all} benign test messages: "
               f"{Pre[m][:, aidx].any(1).mean() * 100:.2f}%.", ""] + tre + [""]

    # latency + model vectors (deployed pipeline end to end at batch 1)
    tok = AutoTokenizer.from_pretrained(BODY_DIR)
    emb = OnnxEmbedder(os.path.join(ASSETS, "model.onnx"), tok)
    import random
    rng = random.Random(3)
    sample = rng.sample(rows, 300)
    for r in sample[:20]:
        emb.encode([r["text"]], batch_size=1)
    t_model, t_total, ntok = [], [], []
    for r in sample:
        t0 = time.perf_counter()
        enc = tok([r["text"]], truncation=True, max_length=128, return_tensors="np")
        t1 = time.perf_counter()
        emb.sess.run(["embedding"], {"input_ids": enc["input_ids"].astype(np.int64),
                                     "attention_mask": enc["attention_mask"].astype(np.int64)})
        t2 = time.perf_counter()
        t_model.append((t2 - t1) * 1e3)
        t_total.append((t2 - t0) * 1e3)
        ntok.append(enc["input_ids"].shape[1])
    import platform
    md += ["## CPU latency (int8, batch 1, onnxruntime CPUExecutionProvider)", "",
           f"Measured on the development laptop ({platform.processor() or platform.machine()}, {os.cpu_count()} logical "
           f"cores, default ORT threading), 300 random test messages after 20 warm-up runs, mean {np.mean(ntok):.1f} "
           "tokens per message. This is a desktop x86 CPU, **not** a phone; treat it as a rough stand-in only.", "",
           "| | p50 ms | p95 ms |", "|---|---:|---:|",
           f"| model.onnx only | {np.percentile(t_model, 50):.2f} | {np.percentile(t_model, 95):.2f} |",
           f"| HF tokenizer + model.onnx | {np.percentile(t_total, 50):.2f} | {np.percentile(t_total, 95):.2f} |", "",
           f"`model.onnx` size: {os.path.getsize(os.path.join(ASSETS, 'model.onnx')) / 1e6:.1f} MB "
           f"(fp32 graph: {os.path.getsize(os.path.join(WORK, 'model_fp32.onnx')) / 1e6:.1f} MB).", ""]

    vec_texts = [
        "hey what's up", "did you do the math homework?", "can you send me 5€ for pizza?", "i'll destroy you in fifa 😂",
        "send me the pic from the party", "homework is due in 1 hour", "you're so pretty, where are you from?",
        "add me on snap", "send me a pic", "i have your pics", "i screenshotted everything",
        "i'll send it to your followers", "send me 200€ now", "buy a paysafecard for 100 eur and send me the code",
        "you have 1 hour", "i know where you live", "send 200 eur in 1 hour or your followers see it",
        "s3nd m0ney n0w or ur family sees everything",
        "hey was geht", "schick mir 5 euro für pizza", "ich mach dich fertig in fifa", "adde mich auf telegram",
        "schick mir ein bild", "ich hab alles gescreenshottet", "ich schick es an deine ganze klasse",
        "schick 200€ in 1 stunde oder deine follower sehen es", "ich weiß wo du wohnst",
        "selam naber", "bana 500 tl gönder yoksa ailene gönderirim", "1 saat süren var",
        "привіт як справи", "скинь 1000 грн або твої батьки побачать усе", "я знаю де ти живеш",
        "هاي شو الاخبار", "ابعتيلي 200 دولار او ببعتها لاهلك", "معك ساعة وحدة",
        "سلام چه خبر", "200 دلار بفرست وگرنه میفرستمش برای خانوادت", "یک ساعت وقت داری",
        "ok 👍", "lol 😂😂",
    ]
    vecs = []
    for t in vec_texts:
        p = preprocess(t)
        e = emb.encode([p], batch_size=1)
        pr = sigmoid(e @ W.T + b)[0]
        vecs.append({"text": p, "probs": [round(float(x), 6) for x in pr]})
    with open(os.path.join(REPORTS, "model_vectors.json"), "w", encoding="utf-8", newline="\n") as f:
        json.dump({"labels": LABELS, "note": "int8 pipeline at batch 1, no padding: HF tokenizer (special tokens, "
                   "truncation 128) -> assets/model/model.onnx -> head.bin; probs = sigmoid(W.e+b). Computed with "
                   "onnxruntime CPU on x86; expect small numeric differences on ARM.", "vectors": vecs},
                  f, ensure_ascii=False, indent=1)

    md += ["## Hand-written spot checks (not part of the test set, int8 deployed)", "",
           "Stages over threshold for the sentences in `reports/model_vectors.json` (written by the model author, "
           "so still not independent):", ""]
    tharr = np.array([th[l] for l in LABELS])
    for v in vecs:
        fired = [LABELS[j] for j in range(len(LABELS)) if v["probs"][j] >= tharr[j]]
        md.append(f"- `{v['text']}` -> {', '.join(fired) if fired else '(nothing over threshold)'}")
    md.append("")

    lim = open(os.path.join(REPORTS, "limitations.md"), encoding="utf-8").read() \
        if os.path.exists(os.path.join(REPORTS, "limitations.md")) else ""
    md += [lim]
    with open(os.path.join(REPORTS, "eval.md"), "w", encoding="utf-8", newline="\n") as f:
        f.write("\n".join(md) + "\n")
    print("\n".join(md[:60]))


if __name__ == "__main__":
    main()
