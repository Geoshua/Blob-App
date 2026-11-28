"""Pick and validate child-facing phrases from child_phrases.json.

Two uses:
  build_prompt(threat, cues, lang)  -> the instruction for the local LLM. It may only
                                       return phrase ids, never free text.
  validate(ids)                     -> drops anything that is not a known phrase id.
  fallback(threat, cues, stage)     -> a fixed selection when no LLM is available
                                       or its answer fails validation.

Run:  /root/venvs/csa/bin/python phrases.py sextortion share_threat payment_demand
"""
import json
from pathlib import Path

_DATA = json.loads((Path(__file__).parent / "child_phrases.json").read_text(encoding="utf-8"))
P = _DATA["phrases"]


def _walk(node):
    if isinstance(node, list):
        for item in node:
            yield item
    else:
        for value in node.values():
            yield from _walk(value)


BY_ID = {p["id"]: p for p in _walk(P)}
OBSERVED = {p["cue"]: p["id"] for p in P["observed"]}


def validate(ids):
    return [i for i in ids if i in BY_ID]


def text(ids, lang="de"):
    return [BY_ID[i][lang] for i in validate(ids)]


def fallback(threat, cues, stage="open"):
    """stage: open -> first screen; yes -> child confirmed or is unsure; no -> child dismissed."""
    if stage == "open":
        seen = [OBSERVED[c] for c in cues if c in OBSERVED][:2]
        return ["open.2", "open.3"] + seen + ["open.4", "q.pressure" if threat != "grooming" else "q.feel"]
    if stage == "no":
        return ["cl.ok", "cl.later"]
    ids = ["re.not_fault", "re.not_alone"]
    ids += [p["id"] for p in P["explain"][threat][:2]]
    ids += [p["id"] for p in P["steps"][threat]]
    ids += ["help.intro", "help.ngk", "help.krisenchat", "help.choice", "par.offer"]
    if threat == "sextortion":
        ids.insert(ids.index("help.choice"), "help.takeitdown")
    return ids


def build_prompt(threat, cues, lang="de", stage="yes"):
    catalogue = "\n".join(f"{p['id']}: {p[lang]}" for p in BY_ID.values())
    rules = "\n".join("- " + r for r in _DATA["how_to_use"]["selection_rules"])
    return (
        "You choose pre-written sentences for a safety app that talks to a young person.\n"
        "You must not write any sentence yourself. Answer only with JSON: {\"phrases\": [ids]}.\n"
        f"Detected pattern: {threat}. Signals seen: {', '.join(cues) or 'none'}. Stage: {stage}.\n"
        f"Rules:\n{rules}\n\nAvailable sentences:\n{catalogue}\n"
    )


if __name__ == "__main__":
    import sys

    threat, cues = sys.argv[1], sys.argv[2:]
    for stage in ("open", "yes", "no"):
        print(f"--- {stage}")
        for line in text(fallback(threat, cues, stage), "de"):
            print("  " + line)
    print("\nprompt length (chars):", len(build_prompt(threat, cues)))
    print("phrase ids:", len(BY_ID))
