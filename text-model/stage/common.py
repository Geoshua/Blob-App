"""Shared constants and helpers for the First10 stage classifier pipeline."""
import json
import os
import struct
import unicodedata

import numpy as np

LABELS = ["NEUTRAL", "CONTACT_FLATTERY", "PLATFORM_SWITCH", "IMAGE_REQUEST", "HAS_MATERIAL_CLAIM",
          "THREAT_EXPOSE", "PAYMENT_DEMAND", "DEADLINE", "GENERAL_THREAT"]
L2I = {l: i for i, l in enumerate(LABELS)}
ALERT_STAGES = ["THREAT_EXPOSE", "PAYMENT_DEMAND", "HAS_MATERIAL_CLAIM", "GENERAL_THREAT"]
LANGS = ["de", "en", "ar", "uk", "fa", "tr"]
BASE_MODEL = "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2"
MAX_LEN = 128
DIM = 384

ML_DIR = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(ML_DIR)
DATA_DIR = os.path.join(ML_DIR, "data")
REPORTS = os.path.join(ML_DIR, "reports")
WORK = os.path.join(ML_DIR, "work")          # large intermediates (git-ignored)
BODY_DIR = os.path.join(WORK, "body")        # fine-tuned sentence-transformers body
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets", "model")
RULES_DIR = os.path.join(ROOT, "app", "src", "main", "assets", "rules")
TEST_RES = os.path.join(ROOT, "app", "src", "test", "resources")

_ZW = dict.fromkeys(map(ord, "​‌‍⁠﻿"))


def preprocess(text: str) -> str:
    """Exactly what the app does before inference: NFKC, lower-case, strip zero-width chars."""
    return unicodedata.normalize("NFKC", text).lower().translate(_ZW)


def read_jsonl(path):
    with open(path, encoding="utf-8") as f:
        return [json.loads(l) for l in f if l.strip()]


def write_jsonl(path, rows):
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")


def label_matrix(rows):
    y = np.zeros((len(rows), len(LABELS)), dtype=np.int64)
    for i, r in enumerate(rows):
        for l in r["labels"]:
            y[i, L2I[l]] = 1
    return y


def sigmoid(x):
    return 1.0 / (1.0 + np.exp(-x))


def write_head(path, W, b):
    W = np.asarray(W, dtype="<f4")
    b = np.asarray(b, dtype="<f4")
    with open(path, "wb") as f:
        f.write(struct.pack("<ii", W.shape[0], W.shape[1]))
        f.write(W.tobytes(order="C"))
        f.write(b.tobytes())


def read_head(path):
    with open(path, "rb") as f:
        n, d = struct.unpack("<ii", f.read(8))
        W = np.frombuffer(f.read(4 * n * d), dtype="<f4").reshape(n, d)
        b = np.frombuffer(f.read(4 * n), dtype="<f4")
    return W, b


class OnnxEmbedder:
    """tokenizer -> ONNX graph -> mean-pooled embedding (what the app runs)."""

    def __init__(self, onnx_path, tokenizer, threads=0):
        import onnxruntime as ort
        so = ort.SessionOptions()
        if threads:
            so.intra_op_num_threads = threads
        self.sess = ort.InferenceSession(onnx_path, so, providers=["CPUExecutionProvider"])
        self.tok = tokenizer

    def encode(self, texts, batch_size=32):
        out = []
        order = np.argsort([len(t) for t in texts])
        for s in range(0, len(texts), batch_size):
            idx = order[s:s + batch_size]
            enc = self.tok([texts[i] for i in idx], padding=True, truncation=True, max_length=MAX_LEN,
                           return_tensors="np")
            emb = self.sess.run(["embedding"], {"input_ids": enc["input_ids"].astype(np.int64),
                                                "attention_mask": enc["attention_mask"].astype(np.int64)})[0]
            out.append((idx, emb))
        res = np.zeros((len(texts), DIM), dtype=np.float32)
        for idx, emb in out:
            res[idx] = emb
        return res
