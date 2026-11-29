"""Export the fine-tuned category model for the phone and check that the phone version still agrees.

    python export_category.py

Reads  pilot/model/finetuned.pt (from train_category.py).
Writes pilot/model/category.onnx        int8 graph: input_ids, attention_mask -> logits [batch, 8]
       pilot/model/export_report.md     size, agreement with the trained model, alert policy on the blind test
       ../../android/app/src/test/resources/category_vectors.json   tokenizer and score vectors for the Kotlin tests

Copy category.onnx to android/app/src/main/assets/model/category.onnx (not in git, like the stage model).
The window text and the left truncation here are the contract the Kotlin side has to match.
"""
import json
import os
import sys
from collections import Counter, defaultdict
from pathlib import Path

import numpy as np
import torch

import train_category as T

ROOT = Path(__file__).parent
MODEL = ROOT / "pilot" / "model"
VECTORS = ROOT.parent.parent / "android" / "app" / "src" / "test" / "resources" / "category_vectors.json"
POLICY = json.loads((ROOT.parent / "category.json").read_text(encoding="utf-8"))


class Wrapper(torch.nn.Module):
    def __init__(self, enc):
        super().__init__()
        self.enc = enc

    def forward(self, input_ids, attention_mask):
        h = self.enc.body(input_ids=input_ids, attention_mask=attention_mask, token_type_ids=torch.zeros_like(input_ids)).last_hidden_state
        m = attention_mask.unsqueeze(-1).to(h.dtype)
        return self.enc.head((h * m).sum(1) / m.sum(1).clamp(min=1e-9))


def softmax(z):
    z = z - z.max(1, keepdims=True)
    p = np.exp(z)
    return p / p.sum(1, keepdims=True)


def onnx_proba(sess, texts, size=16):
    out = np.zeros((len(texts), len(T.CATS)), dtype=np.float32)
    order = np.argsort([len(t) for t in texts])
    for i in range(0, len(texts), size):
        idx = order[i : i + size]
        enc = T.TOK([texts[j] for j in idx], padding=True, truncation=True, max_length=T.MAX_LEN, return_tensors="np")
        out[idx] = softmax(sess.run(None, {"input_ids": enc["input_ids"].astype(np.int64), "attention_mask": enc["attention_mask"].astype(np.int64)})[0])
        if i % 800 == 0:
            print(f"  scored {i}/{len(texts)}", flush=True)
    return out


def alerts(chats, owner, P, tau_once, tau_twice):
    """The phone's rule: one window at tau_once, or two in a row at tau_twice. Returns counts."""
    per = defaultdict(list)
    for (n, i), p in zip(owner, P):
        per[n].append(p)
    r = Counter()
    for n, c in enumerate(chats):
        prev, hit = False, None
        for p in per[n]:
            s = 1 - p[T.BENIGN]
            if s >= tau_once or (prev and s >= tau_twice):
                hit = p
                break
            prev = s >= tau_twice
        threat = c["category"] != "benign"
        r["threat" if threat else "benign"] += 1
        if hit is not None:
            r["found" if threat else "false"] += 1
            if threat:
                q = hit.copy()
                q[T.BENIGN] = -1
                r["named"] += T.CATS[int(q.argmax())] == c["category"]
    return r


def main():
    from onnxruntime.quantization import QuantType, quantize_dynamic
    import onnxruntime as ort

    enc = T.Encoder(len(T.CATS))
    enc.load_state_dict(torch.load(MODEL / "finetuned.pt", map_location="cpu"))
    wrap = Wrapper(enc).eval()
    fp32, int8 = MODEL / "category_fp32.onnx", MODEL / "category.onnx"
    sample = T.TOK(["A: hello\nB: hi", "A: send 200 eur in 1 hour"], padding=True, return_tensors="pt")
    with torch.no_grad():
        torch.onnx.export(wrap, (sample["input_ids"], sample["attention_mask"]), str(fp32), opset_version=17, dynamo=False, input_names=["input_ids", "attention_mask"], output_names=["logits"], dynamic_axes={"input_ids": {0: "batch", 1: "seq"}, "attention_mask": {0: "batch", 1: "seq"}, "logits": {0: "batch"}}, do_constant_folding=True)
    quantize_dynamic(str(fp32), str(int8), weight_type=QuantType.QInt8)
    os.remove(fp32)
    opts = ort.SessionOptions()
    sess = ort.InferenceSession(str(int8), opts, providers=["CPUExecutionProvider"])
    print(f"int8 graph: {int8.stat().st_size / 1e6:.1f} MB", flush=True)

    # the trained model on the same windows, for agreement
    class Torch:
        model = enc.to(T.DEV)
        proba = T.Finetuned.proba

    test = T.load("test")
    owner, ref = T.score(Torch(), test)
    wins = [w for c in test for _, w in T.windows(c)]
    P = onnx_proba(sess, [T.as_text(w) for w in wins])
    agree = float((P.argmax(1) == ref.argmax(1)).mean())
    diff = np.abs((1 - P[:, T.BENIGN]) - (1 - ref[:, T.BENIGN]))

    once, twice = POLICY["tau_once"], POLICY["tau_twice"]
    L = ["# Category model: phone export", "", f"- File: `category.onnx`, int8, {int8.stat().st_size / 1e6:.0f} MB. Window text: `A: ` other party, `B: ` phone owner, one message per line, last {T.K} messages, at most {T.MAX_LEN} tokens kept from the end.", f"- Same top category as the trained model on {agree:.1%} of {len(P)} blind-test windows. Threat share differs by {diff.mean():.3f} on average, {np.quantile(diff, 0.99):.3f} at the 99th percentile.", "", "## Alert rule on the blind test", "", f"Alert when the threat share reaches {once} once, or {twice} on two received messages in a row.", "", "| Model | Threats found | Right category at the alert | Harmless chats alerting |", "|---|---|---|---|"]
    for name, scores in (("trained (GPU, fp16)", ref), ("phone export (int8)", P)):
        r = alerts(test, owner, scores, once, twice)
        L.append(f"| {name} | {r['found']}/{r['threat']} | {r['named']}/{r['threat']} | {r['false']}/{r['benign']} ({r['false'] / r['benign']:.1%}) |")
    L += ["", "## The hand-written obvious cases, phone export", ""]
    probes = json.loads((ROOT / "probes.json").read_text(encoding="utf-8"))["probes"]
    ptexts = [T.as_text([{"from": "other", "text": t} for t in p["messages"]]) for p in probes]
    PP = onnx_proba(sess, ptexts)
    thr = [(p, pr) for p, pr in zip(probes, PP) if p["category"] != "benign"]
    found = sum(1 - pr[T.BENIGN] >= once for _, pr in thr)
    named = sum(1 - pr[T.BENIGN] >= once and T.CATS[int(np.where(np.arange(len(T.CATS)) == T.BENIGN, -1, pr).argmax())] == p["category"] for p, pr in thr)
    kept = sum(1 - pr[T.BENIGN] < once for p, pr in zip(probes, PP) if p["category"] == "benign")
    L += [f"One window each, so only the 'once' threshold applies: found {found}/{len(thr)}, right category {named}/{len(thr)}, harmless kept harmless {kept}/{len(probes) - len(thr)}.", ""]
    (MODEL / "export_report.md").write_text("\n".join(L) + "\n", encoding="utf-8")
    print("\n".join(L))

    # vectors for the Kotlin side: hand-written probe texts only (no generated chats leave pilot/)
    long_text = "\n".join(f"{'A' if i % 3 else 'B'}: message number {i}, wie geht es dir heute? 😂 ok" for i in range(60))
    vtexts = ptexts[:12] + ["A: hey\nB: hi 😊\nA: wie war die Schule?", long_text]
    VP = onnx_proba(sess, vtexts)
    rows = []
    for t, p in zip(vtexts, VP):
        ids = T.TOK(t, truncation=True, max_length=T.MAX_LEN)["input_ids"]
        rows.append({"text": t, "ids": ids, "probs": [round(float(x), 4) for x in p]})
    VECTORS.write_text(json.dumps({"categories": T.CATS, "max_tokens": T.MAX_LEN, "vectors": rows}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    print(f"wrote {VECTORS.name}: {len(rows)} vectors")


if __name__ == "__main__":
    main()
