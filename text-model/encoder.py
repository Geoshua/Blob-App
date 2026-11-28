"""Text encoder shared by training and inference.

intfloat/multilingual-e5-small (MIT licence, 118M parameters, 384-dim).
Mean-pooled, L2-normalised sentence embeddings; the "query: " prefix is
what the model expects for symmetric tasks.
"""
import numpy as np
import torch
from transformers import AutoModel, AutoTokenizer

NAME = "intfloat/multilingual-e5-small"
_tok = None
_model = None


def _load():
    global _tok, _model
    if _model is None:
        torch.set_num_threads(3)
        _tok = AutoTokenizer.from_pretrained(NAME)
        _model = AutoModel.from_pretrained(NAME).eval()
    return _tok, _model


def embed(texts, batch_size=64, max_length=96, progress=False) -> np.ndarray:
    tok, model = _load()
    out = []
    order = np.argsort([len(t) for t in texts])  # batch similar lengths together
    for i in range(0, len(texts), batch_size):
        idx = order[i : i + batch_size]
        batch = tok(["query: " + texts[j] for j in idx], padding=True, truncation=True, max_length=max_length, return_tensors="pt")
        with torch.no_grad():
            hidden = model(**batch).last_hidden_state
        mask = batch["attention_mask"].unsqueeze(-1).float()
        vec = (hidden * mask).sum(1) / mask.sum(1)
        vec = torch.nn.functional.normalize(vec, dim=-1).numpy()
        out.append((idx, vec))
        if progress and (i // batch_size) % 40 == 0:
            print(f"  embedded {min(i + batch_size, len(texts))}/{len(texts)}", flush=True)
    result = np.zeros((len(texts), out[0][1].shape[1]), dtype=np.float32)
    for idx, vec in out:
        result[idx] = vec
    return result
