"""Export Marqo/nsfw-image-detection-384 (ViT-tiny, Apache-2.0) to ONNX.

Writes:
  model/nsfw_vit_tiny_384.onnx        float32
  model/nsfw_vit_tiny_384.int8.onnx   dynamically quantised (smaller, for phones)
  model/preprocess.json               input size, mean/std, label order

Run:  /root/venvs/csa/bin/python export_onnx.py
"""
import json
from pathlib import Path

import numpy as np
import onnxruntime as ort
import timm
import torch
from onnxruntime.quantization import QuantType, quantize_dynamic

REPO = "hf_hub:Marqo/nsfw-image-detection-384"
OUT = Path(__file__).parent / "model"
OUT.mkdir(exist_ok=True)

model = timm.create_model(REPO, pretrained=True).eval()
cfg = timm.data.resolve_data_config({}, model=model)
labels = list(model.pretrained_cfg["label_names"])
size = cfg["input_size"][-1]

fp32 = OUT / f"nsfw_vit_tiny_{size}.onnx"
int8 = OUT / f"nsfw_vit_tiny_{size}.int8.onnx"

dummy = torch.randn(1, 3, size, size)
torch.onnx.export(
    model,
    dummy,
    str(fp32),
    input_names=["pixels"],
    output_names=["logits"],
    dynamic_axes={"pixels": {0: "batch"}, "logits": {0: "batch"}},
    opset_version=17,
    dynamo=False,
)
quantize_dynamic(str(fp32), str(int8), weight_type=QuantType.QUInt8)

(OUT / "preprocess.json").write_text(
    json.dumps(
        {
            "source": "Marqo/nsfw-image-detection-384",
            "licence": "Apache-2.0",
            "input_name": "pixels",
            "output_name": "logits",
            "input_size": size,
            "layout": "NCHW, RGB, float32",
            "resize": f"shorter side to {size} ({cfg['interpolation']}), centre crop {size}",
            "crop_pct": cfg["crop_pct"],
            "mean": list(cfg["mean"]),
            "std": list(cfg["std"]),
            "labels": labels,
            "score": "softmax(logits)[labels.index('NSFW')]",
        },
        indent=2,
    )
)

# Parity check: ONNX against PyTorch on random input.
x = torch.randn(4, 3, size, size)
with torch.no_grad():
    ref = model(x).softmax(-1).numpy()
for path in (fp32, int8):
    sess = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
    logits = sess.run(None, {"pixels": x.numpy()})[0]
    e = np.exp(logits - logits.max(-1, keepdims=True))
    prob = e / e.sum(-1, keepdims=True)
    print(f"{path.name}: {path.stat().st_size / 1e6:.1f} MB, max |p_onnx - p_torch| = {np.abs(prob - ref).max():.4f}")
print("labels:", labels, "| preprocess:", cfg)
