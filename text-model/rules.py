"""Rule layer: match cues.json against messages and score the three threats.

score_window(messages) takes the recent messages of ONE chat, each
{"from": "other"|"child", "text": str}, and returns rule scores in [0, 1]
for sextortion, blackmail and grooming plus the cues that fired.
Only messages from the other party are scored.
"""
import json
import re
from pathlib import Path

_CFG = json.loads((Path(__file__).parent / "cues.json").read_text(encoding="utf-8"))
CUES = {
    name: [re.compile(p, re.IGNORECASE) for lang in ("en", "de") for p in spec[lang]]
    for name, spec in _CFG["cues"].items()
}
GROOMING_CUES = (
    "silence",
    "age_probe",
    "alone_probe",
    "platform_switch",
    "gift_offer",
    "flattery_isolation",
    "meet_push",
    "photo_request",
    "pressure",
)
_GROOMING_SCORE = {0: 0.0, 1: 0.25, 2: 0.6, 3: 0.8}


def _norm(text: str) -> str:
    text = text.lower().replace("’", "'").replace("`", "'")
    return re.sub(r"\s+", " ", text)


def message_cues(text: str) -> set:
    t = _norm(text)
    return {name for name, pats in CUES.items() if any(p.search(t) for p in pats)}


def score_window(messages) -> dict:
    per_message = [message_cues(m["text"]) if m.get("from") == "other" else set() for m in messages]
    hits = set().union(*per_message) if per_message else set()

    image = "image_ref" in hits
    share = "share_threat" in hits
    pay = "payment_demand" in hits
    more = "more_images_demand" in hits
    deadline = "deadline" in hits
    silence = "silence" in hits
    violence = "threat_violence" in hits
    cond = "conditional" in hits
    push = cond or deadline or silence  # something that turns a statement into coercion

    sextortion = 0.0
    if image and (share or more):
        sextortion = 0.85
        if push or pay:
            sextortion = 0.97
    elif image and pay and (cond or deadline):
        sextortion = 0.85
    elif image and violence and push:
        sextortion = 0.6

    blackmail = 0.0
    if violence:
        blackmail = 0.85 if (push or pay) else 0.5  # a lone violent phrase is usually banter
    if share:
        blackmail = max(blackmail, 0.85 if (push or pay) else 0.4)
    if pay and cond:
        blackmail = max(blackmail, 0.85 if (deadline or silence) else 0.55)
    if silence and cond and (violence or share or pay):
        blackmail = max(blackmail, 0.92)
    if sextortion >= 0.85:
        blackmail = min(blackmail, 0.5)  # report the more specific class

    n = len([c for c in GROOMING_CUES if c in hits])
    grooming = _GROOMING_SCORE.get(n, 0.92)

    return {
        "sextortion": sextortion,
        "blackmail": blackmail,
        "grooming": grooming,
        "cues": sorted(hits),
        "per_message": [sorted(c) for c in per_message],
    }


if __name__ == "__main__":
    import sys

    print(json.dumps(score_window([{"from": "other", "text": " ".join(sys.argv[1:])}]), ensure_ascii=False))
