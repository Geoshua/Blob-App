"""Export the fine-tuned body to ONNX (opset 17) fp32 + dynamically int8-quantized, and write vocab.tsv
and the tokenizer parity vectors.

Graph contract: inputs input_ids / attention_mask (int64 [batch, seq], dynamic), single output `embedding`
float32 [batch, 384] = attention-mask-weighted mean pooling, NOT L2-normalised. token_type_ids are baked in
as zeros.
"""
import argparse
import json
import os

import numpy as np
import torch

from common import ASSETS, BODY_DIR, DATA_DIR, DIM, MAX_LEN, TEST_RES, WORK, preprocess, read_jsonl


class Wrapper(torch.nn.Module):
    def __init__(self, bert):
        super().__init__()
        self.bert = bert

    def forward(self, input_ids, attention_mask):
        out = self.bert(input_ids=input_ids, attention_mask=attention_mask,
                        token_type_ids=torch.zeros_like(input_ids))
        tok = out.last_hidden_state
        m = attention_mask.unsqueeze(-1).to(tok.dtype)
        return (tok * m).sum(1) / m.sum(1).clamp(min=1e-9)


def export_onnx(body_dir, fp32_path, int8_path):
    from sentence_transformers import SentenceTransformer
    from onnxruntime.quantization import QuantType, quantize_dynamic
    st = SentenceTransformer(body_dir, device="cpu")
    st.eval()
    wrap = Wrapper(st[0].auto_model).eval()
    tok = st.tokenizer
    enc = tok(["hello world", "send 200 eur in 1 hour"], padding=True, return_tensors="pt")
    with torch.no_grad():
        torch.onnx.export(
            wrap, (enc["input_ids"], enc["attention_mask"]), fp32_path, opset_version=17, dynamo=False,
            input_names=["input_ids", "attention_mask"], output_names=["embedding"],
            dynamic_axes={"input_ids": {0: "batch", 1: "seq"}, "attention_mask": {0: "batch", 1: "seq"},
                          "embedding": {0: "batch"}}, do_constant_folding=True)
    quantize_dynamic(fp32_path, int8_path, weight_type=QuantType.QInt8)
    # parity torch vs fp32 onnx
    import onnxruntime as ort
    with torch.no_grad():
        ref = st.encode(["hello world", "send 200 eur in 1 hour"], convert_to_numpy=True, normalize_embeddings=False)
    for name, p in (("fp32", fp32_path), ("int8", int8_path)):
        sess = ort.InferenceSession(p, providers=["CPUExecutionProvider"])
        assert [i.name for i in sess.get_inputs()] == ["input_ids", "attention_mask"], sess.get_inputs()
        assert [o.name for o in sess.get_outputs()] == ["embedding"]
        emb = sess.run(None, {"input_ids": enc["input_ids"].numpy(), "attention_mask": enc["attention_mask"].numpy()})[0]
        assert emb.shape == (2, DIM) and emb.dtype == np.float32
        cos = (emb * ref).sum(1) / (np.linalg.norm(emb, axis=1) * np.linalg.norm(ref, axis=1))
        print(f"{name}: {os.path.getsize(p) / 1e6:.1f} MB, max|diff| vs torch {np.abs(emb - ref).max():.4f}, cos {cos.round(4)}")
    return tok


def write_vocab(tok, path):
    tj = json.loads(tok.backend_tokenizer.to_str())
    assert tj["model"]["type"] == "Unigram", tj["model"]["type"]
    vocab = tj["model"]["vocab"]
    bad = [(i, p) for i, (p, _) in enumerate(vocab) if "\t" in p or "\n" in p or "\r" in p]
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        for piece, score in vocab:
            f.write(f"{piece}\t{score!r}\n")
    info = {"n_pieces": len(vocab), "first": vocab[:5], "last": vocab[-1], "unk_id": tj["model"].get("unk_id"),
            "pieces_with_tab_or_newline": bad,
            "normalizer": tj["normalizer"] if "precompiled_charsmap" not in json.dumps(tj["normalizer"]) else
            _strip_charsmap(tj["normalizer"]),
            "pre_tokenizer": tj["pre_tokenizer"], "post_processor_type": tj["post_processor"]["type"],
            "added_tokens": [{"id": a["id"], "content": a["content"]} for a in tj["added_tokens"]],
            "tokenizer_len": len(tok)}
    print("vocab pieces", len(vocab), "bad pieces", bad, "unk_id", info["unk_id"])
    return info


def _strip_charsmap(n):
    s = json.loads(json.dumps(n))

    def rec(x):
        if isinstance(x, dict):
            if "precompiled_charsmap" in x:
                x["precompiled_charsmap"] = "<%d base64 chars omitted>" % len(x["precompiled_charsmap"])
            for v in x.values():
                rec(v)
        elif isinstance(x, list):
            for v in x:
                rec(v)
    rec(s)
    return s


def tokenizer_vectors(tok, path):
    rows = read_jsonl(os.path.join(DATA_DIR, "all.jsonl"))
    import random
    rng = random.Random(5)
    texts = []
    for lang in ["de", "en", "ar", "uk", "fa", "tr"]:
        cand = [r for r in rows if r["lang"] == lang]
        for aug in ("none", "none", "none", "none", "emoji", "emoji", "typo", "nopunct", "leet", "leet", "mix"):
            c = [r for r in cand if aug in r["aug"]] or cand
            texts.append(rng.choice(c)["raw"])
        money = [r for r in cand if any(ch in r["raw"] for ch in "€$₺₴£")]
        texts += [r["raw"] for r in rng.sample(money, 4)]
    special = [
        "send 200€ in 1 hour or your followers see it",
        "schick 200 eur in 1 stunde oder deine follower sehen es",
        "m0n3y n0w!!! s3nd 500$ 2 my p4yp4l",
        "$500 £20 ¥1000 ₺250 ₴300 ₿0.01 100% 3:1 12.50€ 1,000.00",
        "😂😂😂",
        "ok 👍🏽 see u 2moro ❤️‍🔥 👨‍👩‍👧",
        "⏰ tick tock ⏰",
        "ＦＵＬＬＷＩＤＴＨ ｔｅｘｔ １２３",
        "ﬁnal oﬀer: ½ price №5 ™ ℡",
        "zero​width‌joiner‍test﻿ ⁠done",
        "ICH WEISS WO DU WOHNST, STRASSE GROẞ",
        "İSTANBUL'DA IŞIK ılık DİYARBAKIR",
        "ça coûte 20 €, señor — naïve façade… “quotes” ‘single’ «guillemets»",
        "multiple   spaces\tand\ttabs\nnewline here",
        "   leading and trailing spaces   ",
        "",
        " ",
        "a",
        "?!?!...,,,;;;:::---___",
        "https://t.me/user_123?start=abc&x=1 @user #tag",
        "user@example.com +49 170 1234567",
        "اَلسَّلَامُ عَلَيْكُمْ كَيْفَ حَالُكَ؟",
        "أُرِيدُ ٥٠٠ دولار خِلالَ ساعَةٍ واحِدَة",
        "بِدّي مَصاري هَلَّأ ١٠٠$",
        "سَلام، حالِت چِطورِه؟ می‌خواهم ببینمت",
        "۲۰۰ هزار تومان تا ۱ ساعت دیگه بفرست، وگرنه می‌فرستم",
        "كتاب ك ي ة ى ؤ ئ إ أ آ پ چ ژ گ ک ی",
        "їжак ґанок єдність і́нший ʼапостроф п'ять п’ять",
        "ПРИВІТ ЯК СПРАВИ??? 100₴",
        "güneş çiçeği öğrenci şişe ığdır",
        "日本語のテキスト 中文文本 한국어",
        "हिन्दी पाठ ไทย עברית",
        "é vs é ; ä vs ä ; ǆ ĳ ŉ",
        "ⓗⓔⓛⓛⓞ 𝓱𝓮𝓵𝓵𝓸 𝐡𝐞𝐥𝐥𝐨 ℌ",
        "x" * 300,
        "1234567890 " * 30,
        " nbsp here　ideographic space",
        "<s> </s> <pad> <unk> <mask>",
        "▁already▁has▁metaspace",
        "soooooo cooooool hahahahahaha !!!!!!!!",
        "wtf lol omg idk tbh rn u r 2 cute 4 me",
        "pay   NOW​ or  ELSE …",
    ]
    long_de = " ".join(r["raw"] for r in rows if r["lang"] == "de")[:3000]
    long_ar = " ".join(r["raw"] for r in rows if r["lang"] == "ar")[:2000]
    long_mix = " ".join(rng.choice(rows)["raw"] for _ in range(80))
    texts += special + [long_de, long_ar, long_mix]
    out, seen = [], set()
    for t in texts:
        p = preprocess(t)
        if p in seen:
            continue
        seen.add(p)
        ids = tok(p, add_special_tokens=True, truncation=True, max_length=MAX_LEN, padding=False)["input_ids"]
        out.append({"text": p, "ids": ids})
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        json.dump(out, f, ensure_ascii=False, indent=0)
    print("tokenizer vectors", len(out), "truncated:", sum(len(o["ids"]) == MAX_LEN for o in out),
          "with <unk>:", sum(3 in o["ids"] for o in out))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--body", default=BODY_DIR)
    ap.add_argument("--out", default=ASSETS)
    args = ap.parse_args()
    os.makedirs(args.out, exist_ok=True)
    os.makedirs(WORK, exist_ok=True)
    fp32 = os.path.join(WORK, "model_fp32.onnx")
    tok = export_onnx(args.body, fp32, os.path.join(args.out, "model.onnx"))
    info = write_vocab(tok, os.path.join(args.out, "vocab.tsv"))
    os.makedirs(os.path.join(os.path.dirname(os.path.abspath(__file__)), "reports"), exist_ok=True)
    with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "reports", "tokenizer_info.json"), "w",
              encoding="utf-8", newline="\n") as f:
        json.dump(info, f, ensure_ascii=False, indent=1)
    tokenizer_vectors(tok, os.path.join(TEST_RES, "tokenizer_vectors.json"))


if __name__ == "__main__":
    main()
