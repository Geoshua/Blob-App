"""First category model on the pilot data.

Two models, both on the encoder family that is already on the phone
(paraphrase-multilingual-MiniLM-L12-v2):

  frozen    per-message embeddings from the stock encoder, pooled over the
            window, logistic regression on top. Also a per-message signal head.
  finetuned the encoder itself trained on the window text with a linear head.

A window is the last K messages of a chat, both sides, ending on a message of
the other party (the app decides when a message is received).

    python train_category.py        # writes pilot/model_report.md, pilot/model/

The model is chosen on dev. Test is reported once for both, for the record.
"""
import json
import os
import random
import sys
from collections import Counter, defaultdict
from pathlib import Path

os.environ.setdefault("HF_HUB_OFFLINE", "1")
import numpy as np
import torch
from sklearn.linear_model import LogisticRegression
from sklearn.metrics import f1_score
from transformers import AutoModel, AutoTokenizer

ROOT = Path(__file__).parent
PILOT = ROOT / "pilot"
TAX = json.loads((ROOT / "taxonomy.json").read_text(encoding="utf-8"))
CATS = list(TAX["categories"])
BENIGN = CATS.index("benign")
SIGNALS = sorted(TAX["signals"])
BASE = "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2"
K = 10
MAX_LEN = 256
DEV = "cuda" if torch.cuda.is_available() else "cpu"
SEED = 3


def load(name):
    return [json.loads(l) for l in (PILOT / f"{name}.jsonl").read_text(encoding="utf-8").splitlines() if l.strip()]


def windows(chat):
    """(index of last message, messages) for every window ending on a message of the other party."""
    m = chat["messages"]
    return [(i, m[max(0, i - K + 1) : i + 1]) for i in range(len(m)) if m[i]["from"] == "other"]


def train_windows(chats):
    """Benign: every window. Threat: windows from the turning point on; earlier ones are ambiguous and left out."""
    X, y = [], []
    for c in chats:
        if c.get("agreed") is False:
            continue
        w = windows(c)
        if c["category"] != "benign":
            t = c["turn_index"]
            w = [x for x in w if x[0] >= t] if isinstance(t, int) else w[-1:]
            w = w or windows(c)[-1:]
        X += [x[1] for x in w]
        y += [CATS.index(c["category"])] * len(w)
    return X, np.array(y)


def as_text(win):
    return "\n".join(("A: " if m["from"] == "other" else "B: ") + m["text"] for m in win)


# ---------- encoder ----------
class Encoder(torch.nn.Module):
    def __init__(self, n_out=0):
        super().__init__()
        self.body = AutoModel.from_pretrained(BASE)
        self.head = torch.nn.Linear(384, n_out) if n_out else None
        self.drop = torch.nn.Dropout(0.1)

    def forward(self, **b):
        h = self.body(**b).last_hidden_state
        mask = b["attention_mask"].unsqueeze(-1).float()
        v = (h * mask).sum(1) / mask.sum(1)
        return self.head(self.drop(v)) if self.head else v


TOK = AutoTokenizer.from_pretrained(BASE)
TOK.truncation_side = "left"  # keep the newest messages


def batches(texts, size):
    order = np.argsort([len(t) for t in texts])
    for i in range(0, len(texts), size):
        idx = order[i : i + size]
        enc = TOK([texts[j] for j in idx], padding=True, truncation=True, max_length=MAX_LEN, return_tensors="pt").to(DEV)
        yield idx, enc


@torch.no_grad()
def run(model, texts, size=64):
    model.eval()
    out = None
    for idx, enc in batches(texts, size):
        with torch.autocast(DEV, enabled=DEV == "cuda"):
            v = model(**enc).float().cpu().numpy()
        if out is None:
            out = np.zeros((len(texts), v.shape[1]), dtype=np.float32)
        out[idx] = v
    return out


# ---------- frozen model ----------
class Frozen:
    name = "frozen"

    def __init__(self, chats):
        self.enc = Encoder().to(DEV)
        self.cache = {}
        X, y = train_windows(chats)
        self.clf = LogisticRegression(C=4.0, max_iter=3000, class_weight="balanced").fit(self.features(X), y)
        # signal head: one message, many labels
        msgs = [m for c in chats for m in c["messages"] if m["from"] == "other"]
        E = self.embed([m["text"] for m in msgs])
        self.sig = {}
        for s in SIGNALS:
            t = np.array([s in m["signals"] for m in msgs])
            if t.sum() >= 5:
                self.sig[s] = LogisticRegression(C=4.0, max_iter=2000, class_weight="balanced").fit(E, t)

    def embed(self, texts):
        new = [t for t in dict.fromkeys(texts) if t not in self.cache]
        if new:
            v = run(self.enc, new)
            v /= np.linalg.norm(v, axis=1, keepdims=True)
            self.cache.update(zip(new, v))
        return np.stack([self.cache[t] for t in texts])

    def features(self, wins):
        self.embed([m["text"] for w in wins for m in w])
        zero = np.zeros(384, dtype=np.float32)
        rows = []
        for w in wins:
            o = np.stack([self.cache[m["text"]] for m in w if m["from"] == "other"])
            c = [self.cache[m["text"]] for m in w if m["from"] == "child"]
            rows.append(np.concatenate([o.mean(0), o.max(0), np.mean(c, 0) if c else zero]))
        return np.stack(rows)

    def proba(self, wins):
        return self.clf.predict_proba(self.features(wins))

    def signal_f1(self, chats):
        msgs = [m for c in chats for m in c["messages"] if m["from"] == "other"]
        E = self.embed([m["text"] for m in msgs])
        rows, tp, fp, fn = [], 0, 0, 0
        for s, clf in self.sig.items():
            t = np.array([s in m["signals"] for m in msgs])
            p = clf.predict(E)
            a, b, c = int((t & p).sum()), int((~t & p).sum()), int((t & ~p).sum())
            tp, fp, fn = tp + a, fp + b, fn + c
            rows.append((s, int(t.sum()), a / (a + b) if a + b else 0, a / (a + c) if a + c else 0, 2 * a / (2 * a + b + c) if a else 0))
        return rows, 2 * tp / (2 * tp + fp + fn)


# ---------- fine-tuned model ----------
class Finetuned:
    name = "finetuned"

    def __init__(self, chats, dev, epochs=3):
        torch.manual_seed(SEED)
        random.seed(SEED)
        self.model = Encoder(len(CATS)).to(DEV)
        X, y = train_windows(chats)
        texts = [as_text(w) for w in X]
        count = Counter(y.tolist())
        weight = torch.tensor([len(y) / (len(CATS) * count[i]) for i in range(len(CATS))], dtype=torch.float32, device=DEV)
        opt = torch.optim.AdamW([{"params": self.model.body.parameters(), "lr": 3e-5}, {"params": self.model.head.parameters(), "lr": 1e-3}], weight_decay=0.01)
        steps = epochs * -(-len(texts) // 16)
        sched = torch.optim.lr_scheduler.OneCycleLR(opt, max_lr=[3e-5, 1e-3], total_steps=steps, pct_start=0.1)
        scaler = torch.amp.GradScaler(enabled=DEV == "cuda")
        yt = torch.tensor(y, device=DEV)
        best, self.log = -1, []
        for ep in range(epochs):
            self.model.train()
            perm = list(range(len(texts)))
            random.shuffle(perm)
            total = 0.0
            for i in range(0, len(perm), 16):
                idx = perm[i : i + 16]
                enc = TOK([texts[j] for j in idx], padding=True, truncation=True, max_length=MAX_LEN, return_tensors="pt").to(DEV)
                with torch.autocast(DEV, enabled=DEV == "cuda"):
                    loss = torch.nn.functional.cross_entropy(self.model(**enc).float(), yt[idx], weight=weight, label_smoothing=0.05)
                opt.zero_grad()
                scaler.scale(loss).backward()
                scaler.step(opt)
                scaler.update()
                sched.step()
                total += loss.item() * len(idx)
            f1 = metrics(dev, *score(self, dev))["macro_f1"]
            self.log.append((ep + 1, total / len(perm), f1))
            print(f"  epoch {ep + 1}: loss {total / len(perm):.3f}, dev macro-F1 {f1:.3f}", flush=True)
            if f1 > best:
                best = f1
                state = {k: v.detach().clone() for k, v in self.model.state_dict().items()}
        self.model.load_state_dict(state)

    def proba(self, wins):
        z = run(self.model, [as_text(w) for w in wins])
        z -= z.max(1, keepdims=True)
        p = np.exp(z)
        return p / p.sum(1, keepdims=True)


# ---------- evaluation ----------
BUDGET = 0.10  # share of harmless dev chats that may alert at any point


def score(model, chats):
    wins, owner = [], []
    for n, c in enumerate(chats):
        for i, w in windows(c):
            wins.append(w)
            owner.append((n, i))
    return owner, model.proba(wins)


def decide(P, tau):
    """Highest category, or with a threshold: harmless unless the threat share reaches tau."""
    if tau is None:
        return P.argmax(1)
    Q = P.copy()
    Q[:, BENIGN] = -1
    return np.where(1 - P[:, BENIGN] >= tau, Q.argmax(1), BENIGN)


def metrics(chats, owner, P, tau=None, keep=None):
    """Chat level. 'final' = the label on the last window. 'alert' = any window not benign."""
    pred = decide(P, tau)
    per = defaultdict(list)
    for (n, i), k in zip(owner, pred):
        per[n].append((i, int(k)))
    true, final, alert, delay = [], [], [], []
    for n, c in enumerate(chats):
        if keep and not keep(c):
            continue
        seq = per[n]
        true.append(CATS.index(c["category"]))
        final.append(seq[-1][1])
        first = next((i for i, k in seq if k != BENIGN), None)
        alert.append(first is not None)
        if c["category"] != "benign" and first is not None and isinstance(c["turn_index"], int):
            delay.append(first - c["turn_index"])
    true, final, alert = np.array(true), np.array(final), np.array(alert)
    threat = true != BENIGN
    conf = Counter(zip(true.tolist(), final.tolist()))
    return {
        "n": len(true),
        "accuracy": float((true == final).mean()),
        "macro_f1": float(f1_score(true, final, labels=range(len(CATS)), average="macro", zero_division=0)),
        "recall": {CATS[k]: (int(((true == k) & (final == k)).sum()), int((true == k).sum())) for k in range(len(CATS))},
        "found": {CATS[k]: (int(((true == k) & (final != BENIGN)).sum()), int((true == k).sum())) for k in range(len(CATS)) if k != BENIGN},
        "threat_found": (int((final[threat] != BENIGN).sum()), int(threat.sum())),
        "threat_named": (int((final[threat] == true[threat]).sum()), int(threat.sum())),
        "benign_final": (int((final[~threat] != BENIGN).sum()), int((~threat).sum())),
        "benign_alert_any": (int(alert[~threat].sum()), int((~threat).sum())),
        "delay": (int(np.sum(np.array(delay) < 0)), int(np.sum(np.abs(delay) <= 1)) if delay else 0, len(delay)),
        "confusion": {f"{CATS[a]}>{CATS[b]}": v for (a, b), v in sorted(conf.items()) if a != b},
    }


def tune(chats, owner, P):
    """Lowest threshold that keeps harmless dev chats alerting at any point within the budget."""
    for tau in np.arange(0.30, 0.991, 0.02):
        b = metrics(chats, owner, P, tau)["benign_alert_any"]
        if b[0] <= BUDGET * b[1]:
            return float(round(tau, 2))
    return 0.99


def rules_eval(chats):
    sys.path.insert(0, str(ROOT.parent))
    from rules import score_window

    thr = json.loads((ROOT.parent / "thresholds.json").read_text())["threshold"]["rules"]
    hit = np.array([any(score_window(c["messages"])[t] >= thr[t] for t in thr) for c in chats])
    threat = np.array([c["category"] != "benign" for c in chats])
    return (int(hit[threat].sum()), int(threat.sum())), (int(hit[~threat].sum()), int((~threat).sum()))


def frac(x):
    return f"{x[0]}/{x[1]}"


def probes(model, tau):
    data = json.loads((ROOT / "probes.json").read_text(encoding="utf-8"))["probes"]
    P = model.proba([[{"from": "other", "text": t} for t in p["messages"]] for p in data])
    pred = decide(P, tau)
    return [(p["kind"], p["lang"], p["category"], CATS[k], float(1 - pr[BENIGN])) for p, pr, k in zip(data, P, pred)]


R1 = "test, round 1 (chats with build-up)"


def main():
    train, dev, test = load("train"), load("dev"), load("test")
    print(f"train {len(train)} chats, dev {len(dev)}, test {len(test)}; device {DEV}", flush=True)
    frozen = Frozen(train)
    print("frozen fitted", flush=True)
    fine = Finetuned(train, dev)
    models = {"frozen": frozen, "finetuned": fine}
    S = {name: {"dev": score(m, dev), "test": score(m, test)} for name, m in models.items()}
    tau = {name: tune(dev, *S[name]["dev"]) for name in models}
    subsets = {
        "test, all": None,
        R1: lambda c: c["conv_id"][0] == "t",
        "test, round 2 (short blunt, more harmless)": lambda c: c["conv_id"][0] == "u",
        "test, round 3 (varied contexts)": lambda c: c["conv_id"][0] == "s",
        "test, 1-3 message chats only": lambda c: c["card"]["length"] == "tiny",
    }
    res = {name: {"tau": tau[name], "dev": metrics(dev, *S[name]["dev"], tau[name]), "dev_argmax": metrics(dev, *S[name]["dev"])} for name in models}
    for name in models:
        for label, keep in subsets.items():
            res[name][label] = metrics(test, *S[name]["test"], tau[name], keep)
        res[name]["test r1 argmax"] = metrics(test, *S[name]["test"], None, subsets[R1])
    chosen = max(models, key=lambda n: (res[n]["dev"]["threat_named"][0], res[n]["dev"]["macro_f1"]))
    X, y = train_windows(train)

    L = ["# Category model, after data round three", "", f"Train {len(train)} chats ({len(y)} windows), dev {len(dev)}, blind test {len(test)}. Window: last {K} messages, both sides. Encoder: `{BASE}`.", "", f"Alert threshold per model: the lowest value at which at most {BUDGET:.0%} of harmless dev chats alert at any point. frozen {tau['frozen']}, finetuned {tau['finetuned']}.", "", f"**Chosen on dev (most threat chats with the right category): {chosen}.**", ""]
    head = ["Set", "Model", "Threats found", "Right category", "Harmless flagged at the end", "Harmless alerted at any point", "Macro-F1"]
    L += ["## Chat-level results", "", "| " + " | ".join(head) + " |", "|" + "---|" * len(head)]
    for label in ["dev"] + list(subsets):
        for name in models:
            r = res[name][label]
            L.append(f"| {label} | {name} | {frac(r['threat_found'])} | {frac(r['threat_named'])} | {frac(r['benign_final'])} | {frac(r['benign_alert_any'])} | {r['macro_f1']:.2f} |")
        if label != "dev":
            keep = subsets[label]
            rt, rb = rules_eval([c for c in test if not keep or keep(c)])
            L.append(f"| {label} | cue rules | {frac(rt)} | n/a | {frac(rb)} | | |")
    L += [""]
    old = PILOT / "model" / "results_r1.json"
    if old.exists():
        o = json.loads(old.read_text())
        L += ["## Before and after, same 80 round-1 test chats, no threshold", "", "| Model | Trained on | Threats found | Right category | Harmless flagged at the end | Harmless alerted at any point |", "|---|---|---|---|---|---|"]
        for name in models:
            a, b = o[name]["test"], res[name]["test r1 argmax"]
            L += [f"| {name} | round 1 | {frac(a['threat_found'])} | {frac(a['threat_named'])} | {frac(a['benign_final'])} | {frac(a['benign_alert_any'])} |", f"| {name} | rounds 1-3 | {frac(b['threat_found'])} | {frac(b['threat_named'])} | {frac(b['benign_final'])} | {frac(b['benign_alert_any'])} |"]
        L += [""]
    r = res[chosen]["test, all"]
    L += [f"## Per category, {chosen}, all test chats", "", "| Category | Found | Right category |", "|---|---|---|"]
    L += [f"| {c} | {frac(r['found'][c]) if c in r['found'] else 'n/a'} | {frac(r['recall'][c])} |" for c in CATS]
    L += ["", f"Confusions: {r['confusion'] or 'none'}", "", f"First alert before the labelled turning point in {r['delay'][0]} of {r['delay'][2]} alerted threat chats, within one message of it in {r['delay'][1]}.", ""]
    L += ["## Fine-tuning log", ""] + [f"- epoch {e}: loss {l:.3f}, dev macro-F1 {f:.3f}" for e, l, f in fine.log] + [""]

    srows, micro = frozen.signal_f1(test)
    L += ["## Signal head (frozen encoder, per message, blind test)", "", f"Micro-F1 {micro:.2f} against the writer's labels.", "", "| Signal | Messages | Precision | Recall | F1 |", "|---|---|---|---|---|"]
    L += [f"| {s} | {n} | {p:.2f} | {r_:.2f} | {f:.2f} |" for s, n, p, r_, f in sorted(srows, key=lambda x: -x[4])] + [""]

    L += ["## The 42 hand-written obvious cases", ""]
    for name, m in models.items():
        pr = probes(m, tau[name])
        thr = [x for x in pr if x[2] != "benign"]
        L += [f"- **{name}:** threat cases found {sum(x[3] != 'benign' for x in thr)}/{len(thr)}, right category {sum(x[3] == x[2] for x in thr)}/{len(thr)}, harmless cases kept harmless {sum(x[3] == 'benign' for x in pr if x[2] == 'benign')}/{len(pr) - len(thr)}"]
    L += ["", f"Detail for {chosen} (score = threat share, alert from {tau[chosen]}):", "", "| Case | Lang | Expected | Model says | Score |", "|---|---|---|---|---|"]
    L += [f"| {k} | {l} | {e} | {'**' + g + '**' if g != e else g} | {c:.2f} |" for k, l, e, g, c in probes(models[chosen], tau[chosen])] + [""]
    (PILOT / "model_report.md").write_text("\n".join(L) + "\n", encoding="utf-8")
    (PILOT / "model").mkdir(exist_ok=True)
    torch.save(fine.model.state_dict(), PILOT / "model" / "finetuned.pt")
    json.dump(res, open(PILOT / "model" / "results.json", "w"), indent=1)
    print("\n".join(L))


if __name__ == "__main__":
    main()
