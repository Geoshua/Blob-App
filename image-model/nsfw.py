"""Shared inference code: preprocess exactly as preprocess.json says, return P(NSFW).

Images are decoded in memory only; nothing is written anywhere.
"""
import json
from pathlib import Path

import numpy as np
import onnxruntime as ort
from PIL import Image

ROOT = Path(__file__).parent
PRE = json.loads((ROOT / "model" / "preprocess.json").read_text())
SIZE = PRE["input_size"]
MEAN = np.array(PRE["mean"], dtype=np.float32).reshape(3, 1, 1)
STD = np.array(PRE["std"], dtype=np.float32).reshape(3, 1, 1)
NSFW = PRE["labels"].index("NSFW")


def load_session(variant: str = "int8") -> ort.InferenceSession:
    name = f"nsfw_vit_tiny_{SIZE}.int8.onnx" if variant == "int8" else f"nsfw_vit_tiny_{SIZE}.onnx"
    opts = ort.SessionOptions()
    opts.intra_op_num_threads = 2
    return ort.InferenceSession(str(ROOT / "model" / name), opts, providers=["CPUExecutionProvider"])


def preprocess(img: Image.Image) -> np.ndarray:
    img = img.convert("RGB")
    w, h = img.size
    scale = SIZE / min(w, h)
    img = img.resize((max(SIZE, round(w * scale)), max(SIZE, round(h * scale))), Image.BICUBIC)
    w, h = img.size
    left, top = (w - SIZE) // 2, (h - SIZE) // 2
    img = img.crop((left, top, left + SIZE, top + SIZE))
    x = np.asarray(img, dtype=np.float32).transpose(2, 0, 1) / 255.0
    return ((x - MEAN) / STD)[None]


def score(sess: ort.InferenceSession, img: Image.Image) -> float:
    logits = sess.run(None, {PRE["input_name"]: preprocess(img)})[0][0]
    e = np.exp(logits - logits.max())
    return float((e / e.sum())[NSFW])
