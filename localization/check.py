"""Validate the draft translations in localization/.

Run from the repository root:  python -I localization/check.py
Exit code 0 when everything passes, 1 otherwise. Uses only the standard library.
"""
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

HERE = Path(__file__).resolve().parent
REPO = HERE.parent
QDIR = REPO / "android" / "app" / "src" / "main" / "assets" / "questionnaire"
XML_EN = REPO / "android" / "app" / "src" / "main" / "res" / "values" / "strings_checkin.xml"
CUES_EN = REPO / "text-model" / "cues.json"
SRC = HERE / "source" / "guide"

LANGS = ["ar", "uk", "fa", "kmr", "es"]
SCENARIOS = ["sextortion", "image_pressure", "unwanted_image", "grooming_signs", "meeting", "unsure"]
FLAGS = {"image_sent", "payment_demanded", "paid", "threat_made", "knows_person_offline", "meeting_planned", "wants_adult"}
STEP_ICONS = {"calm": "heart", "dont_pay": "ban", "evidence": "clipboard", "block": "user-x",
              "take_it_down": "image-off", "police": "shield", "support": "users"}
ACTION_KINDS = {"next", "jump", "evidence", "open_chat_app", "take_it_down", "report", "call", "hand_off", "done"}
# action kinds each step must carry, in order (the last step of a file ends with done instead of next)
STEP_ACTIONS = {"calm": ["next", "jump"], "dont_pay": ["next"], "evidence": ["evidence", "next"],
                "block": ["open_chat_app", "next"], "take_it_down": ["take_it_down", "next"],
                "police": ["report", "next"], "support": ["call", "call", "done"]}
STEP_KEYS = {"id", "icon", "title", "body", "extra", "show_if", "front_if_flag", "front_title", "actions"}
REQUIRED_SHOW_IF = {
    ("sextortion", "take_it_down"): {"any_flag": ["image_sent"], "or_unsure_on": "q3"},
    ("image_pressure", "take_it_down"): {"any_flag": ["image_sent"], "or_unsure_on": "q2"},
    ("meeting", "police"): {"any_flag": ["meeting_planned"]},
}
Q_TEXT_KEYS = {"label", "text", "lines"}
G_TEXT_KEYS = {"title", "body", "text", "front_title", "label"}
OPENER_KEYS = {"draft", "yes", "no", "unsure", "no_end", "finished", "openers"}
KEEP_TERMS = ["Nummer gegen Kummer", "Take It Down", "Instagram", "WhatsApp", "Safety Buddy"]
SOURCE_BANNED = re.compile(r"\b(abuse|victim|offender|missbrauch|opfer|täter)", re.I)
BIDI = "⁦⁧⁨⁩‎‏"

errors = []
counts = {}


def err(path, msg):
    errors.append(f"{path.relative_to(REPO) if isinstance(path, Path) else path}: {msg}")


def load(path):
    try:
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    except FileNotFoundError:
        err(path, "missing")
    except (json.JSONDecodeError, UnicodeDecodeError) as e:
        err(path, f"does not parse: {e}")
    return None


# ------------------------------------------------------------------ text checks

def numbers(s):
    s = "".join(c for c in s if c not in BIDI)
    return sorted(re.sub(r"\s", "", m) for m in re.findall(r"[0-9][0-9 ]*[0-9]|[0-9]", s))


def check_text_pair(path, where, en, tr, is_label):
    if not isinstance(tr, str) or not tr.strip():
        err(path, f"{where}: empty or not a string")
        return
    if "@@MISSING" in tr:
        err(path, f"{where}: untranslated placeholder")
    if "!" in tr:
        err(path, f"{where}: exclamation mark")
    if is_label and tr.rstrip().endswith("."):
        err(path, f"{where}: button/label ends with a period")
    if numbers(en) != numbers(tr):
        err(path, f"{where}: phone numbers differ from English {numbers(en)} vs {numbers(tr)} (keep Western digits)")
    if re.search(r"[٠-٩۰-۹]", tr):
        err(path, f"{where}: Eastern Arabic/Persian digits; phone numbers stay Western")
    for term in KEEP_TERMS:
        if term in en and term not in tr:
            err(path, f"{where}: '{term}' must stay untranslated")


def check_source_text(path, where, s, is_label):
    if not isinstance(s, str) or not s.strip():
        err(path, f"{where}: empty or not a string")
        return
    if "!" in s:
        err(path, f"{where}: exclamation mark")
    if is_label and s.rstrip().endswith("."):
        err(path, f"{where}: button/label ends with a period")
    if SOURCE_BANNED.search(s):
        err(path, f"{where}: banned word (abuse/victim/offender)")


# ------------------------------------------------------------------ structure

def skeleton(obj, text_keys):
    """Replace every translatable text with a placeholder so two files can be compared by shape."""
    if isinstance(obj, dict):
        out = {}
        for k, v in obj.items():
            if k in text_keys and isinstance(v, str):
                out[k] = "<text>"
            elif k in text_keys and isinstance(v, list) and all(isinstance(x, str) for x in v):
                out[k] = ["<text>"] * len(v)
            else:
                out[k] = skeleton(v, text_keys)
        return out
    if isinstance(obj, list):
        return [skeleton(x, text_keys) for x in obj]
    return obj


def text_pairs(en, tr, text_keys, where=""):
    """Yield (where, english, translated, is_label) for matching text fields of two same-shaped trees."""
    if isinstance(en, dict) and isinstance(tr, dict):
        for k, v in en.items():
            if k not in tr:
                continue
            w = f"{where}/{k}"
            if k in text_keys and isinstance(v, str):
                yield w, v, tr[k], k == "label"
            elif k in text_keys and isinstance(v, list):
                for i, (a, b) in enumerate(zip(v, tr[k])):
                    yield f"{w}[{i}]", a, b, False
            else:
                yield from text_pairs(v, tr[k], text_keys, w)
    elif isinstance(en, list) and isinstance(tr, list):
        for i, (a, b) in enumerate(zip(en, tr)):
            yield from text_pairs(a, b, text_keys, f"{where}[{i}]")


def first_diff(a, b, where=""):
    if type(a) is not type(b):
        return f"{where or '/'}: {type(a).__name__} vs {type(b).__name__}"
    if isinstance(a, dict):
        if list(a.keys()) != list(b.keys()):
            return f"{where or '/'}: keys {list(a.keys())} vs {list(b.keys())}"
        for k in a:
            d = first_diff(a[k], b[k], f"{where}/{k}")
            if d:
                return d
    elif isinstance(a, list):
        if len(a) != len(b):
            return f"{where or '/'}: {len(a)} items vs {len(b)}"
        for i, (x, y) in enumerate(zip(a, b)):
            d = first_diff(x, y, f"{where}[{i}]")
            if d:
                return d
    elif a != b:
        return f"{where or '/'}: {a!r} vs {b!r}"
    return None


# ------------------------------------------------------------------ guide schema

def questionnaire_unsure_nodes(scenario):
    q = load(QDIR / f"{scenario}.en.json")
    if not q:
        return set()
    return {nid for nid, n in q["nodes"].items() if any(a.get("icon") == "unsure" for a in n.get("answers", []))}


def check_guide_schema(path, g, scenario, lang):
    if list(g.keys()) != ["id", "version", "draft", "steps"]:
        err(path, f"top-level keys must be id, version, draft, steps (got {list(g.keys())})")
    if g.get("id") != f"{scenario}.{lang}":
        err(path, f"id must be '{scenario}.{lang}'")
    if g.get("version") != 1:
        err(path, "version must be 1")
    steps = g.get("steps")
    if not isinstance(steps, list) or not steps:
        err(path, "steps must be a non-empty list")
        return
    if len(steps) > 7:
        err(path, "more than 7 steps")
    ids = [s.get("id") for s in steps]
    if len(set(ids)) != len(ids):
        err(path, f"duplicate step ids {ids}")
    order = list(STEP_ICONS)
    if [order.index(i) for i in ids if i in order] != sorted(order.index(i) for i in ids if i in order):
        err(path, f"steps out of order {ids}")
    if ids[-1] != "support":
        err(path, "last step must be support")
    unsure_nodes = questionnaire_unsure_nodes(scenario)
    for n, st in enumerate(steps):
        w = f"steps[{n}]"
        sid = st.get("id")
        if sid not in STEP_ICONS:
            err(path, f"{w}: unknown step id {sid!r}")
            continue
        extra_keys = set(st) - STEP_KEYS
        if extra_keys:
            err(path, f"{w}: unknown keys {sorted(extra_keys)}")
        for k in ("icon", "title", "body", "actions"):
            if k not in st:
                err(path, f"{w}: missing {k}")
        if st.get("icon") != STEP_ICONS[sid]:
            err(path, f"{w}: icon for {sid} must be {STEP_ICONS[sid]!r}")
        if "extra" in st:
            ex = st["extra"]
            if sid != "calm":
                err(path, f"{w}: extra only allowed on calm")
            if not isinstance(ex, dict) or set(ex) != {"if_cue", "text"} or ex.get("if_cue") != "deadline":
                err(path, f"{w}: extra must be {{if_cue: 'deadline', text}}")
        if "show_if" in st:
            si = st["show_if"]
            if not isinstance(si, dict) or "any_flag" not in si or not set(si) <= {"any_flag", "or_unsure_on"}:
                err(path, f"{w}: show_if must have any_flag and optional or_unsure_on")
            else:
                if not isinstance(si["any_flag"], list) or not set(si["any_flag"]) <= FLAGS:
                    err(path, f"{w}: show_if.any_flag must list known flags")
                if "or_unsure_on" in si and si["or_unsure_on"] not in unsure_nodes:
                    err(path, f"{w}: or_unsure_on {si['or_unsure_on']!r} is not a question with an unsure answer")
        want = REQUIRED_SHOW_IF.get((scenario, sid))
        if want is not None and st.get("show_if") != want:
            err(path, f"{w}: show_if must be {want}")
        if want is None and "show_if" in st:
            err(path, f"{w}: unexpected show_if")
        if ("front_if_flag" in st or "front_title" in st) and sid != "support":
            err(path, f"{w}: front_if_flag/front_title only on support")
        if sid == "support" and (st.get("front_if_flag") != "wants_adult" or "front_title" not in st):
            err(path, f"{w}: support needs front_if_flag 'wants_adult' and front_title")
        acts = st.get("actions", [])
        kinds = []
        for a_n, a in enumerate(acts):
            aw = f"{w}.actions[{a_n}]"
            if not isinstance(a, dict) or "kind" not in a or "label" not in a:
                err(path, f"{aw}: every action needs kind and label")
                continue
            kind = a["kind"]
            kinds.append(kind)
            allowed = {"kind", "label"} | ({"to"} if kind == "jump" else set()) | ({"number"} if kind == "call" else set())
            if set(a) - allowed:
                err(path, f"{aw}: unexpected keys {sorted(set(a) - allowed)}")
            if kind not in ACTION_KINDS:
                err(path, f"{aw}: unknown kind {kind!r}")
            if kind == "jump" and a.get("to") not in ids:
                err(path, f"{aw}: jump target {a.get('to')!r} is not a step of this file")
            if kind == "call" and a.get("number") not in ("116111", "110"):
                err(path, f"{aw}: call number must be '116111' or '110'")
        expected = list(STEP_ACTIONS[sid])
        if n == len(steps) - 1 and expected[-1] == "next":
            expected[-1] = "done"
        if kinds != expected:
            err(path, f"{w}: action kinds {kinds}, expected {expected}")
        if sid == "calm" and any(a.get("kind") == "jump" and a.get("to") != "support" for a in acts):
            err(path, f"{w}: calm's jump must go to support")
        if sid == "support" and [a.get("number") for a in acts if a.get("kind") == "call"] != ["116111", "110"]:
            err(path, f"{w}: support calls must be 116111 then 110")


def check_openers_schema(path, o):
    if set(o) != OPENER_KEYS:
        err(path, f"keys must be exactly {sorted(OPENER_KEYS)} (got {sorted(o)})")
    ops = o.get("openers")
    if not isinstance(ops, dict) or list(ops) != SCENARIOS:
        err(path, f"openers must have the six scenarios in order {SCENARIOS}")


def opener_pairs(en, tr):
    for k in ("yes", "no", "unsure", "no_end", "finished"):
        yield k, en.get(k, ""), tr.get(k, ""), k in ("yes", "no", "unsure")
    for k, v in (en.get("openers") or {}).items():
        yield f"openers/{k}", v, (tr.get("openers") or {}).get(k, ""), False


# ------------------------------------------------------------------ xml

PLACEHOLDER = re.compile(r"%(?:\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[sdfxXc]|\\n")


def read_strings(path):
    try:
        root = ET.parse(path).getroot()
    except FileNotFoundError:
        err(path, "missing")
        return None
    except ET.ParseError as e:
        err(path, f"XML does not parse: {e}")
        return None
    out = {}
    for el in root.findall("string"):
        out[el.get("name")] = el.text or ""
    return out


def check_strings(lang, en):
    path = HERE / lang / "strings_checkin.xml"
    tr = read_strings(path)
    if tr is None:
        return
    if list(tr) != list(en):
        err(path, f"string names differ from English: missing {sorted(set(en) - set(tr))}, extra {sorted(set(tr) - set(en))}")
    for name, en_text in en.items():
        t = tr.get(name)
        if t is None:
            continue
        if sorted(PLACEHOLDER.findall(en_text)) != sorted(PLACEHOLDER.findall(t)):
            err(path, f"{name}: placeholders {PLACEHOLDER.findall(en_text)} vs {PLACEHOLDER.findall(t)}")
        if re.search(r"(?<!\\)['\"]", t):
            err(path, f"{name}: unescaped apostrophe or quote (use \\' or ʼ)")
        if "!" in t:
            err(path, f"{name}: exclamation mark")
        if not t.strip() or "@@MISSING" in t:
            err(path, f"{name}: empty or untranslated")
        for term in KEEP_TERMS:
            if term in en_text and term not in t:
                err(path, f"{name}: '{term}' must stay untranslated")
        if numbers(en_text) != numbers(t):
            err(path, f"{name}: numbers differ from English")


# ------------------------------------------------------------------ cues

def check_cues(lang, cue_names):
    path = HERE / lang / "cues.json"
    c = load(path)
    if c is None:
        return
    if c.get("lang") != lang:
        err(path, f"lang must be {lang!r}")
    if c.get("draft") is not True:
        err(path, "draft must be true")
    cues = c.get("cues")
    if not isinstance(cues, dict):
        err(path, "cues must be an object")
        return
    if set(cues) != set(cue_names):
        err(path, f"cue names differ: missing {sorted(set(cue_names) - set(cues))}, extra {sorted(set(cues) - set(cue_names))}")
    for name, pats in cues.items():
        if not isinstance(pats, list) or not pats:
            err(path, f"{name}: needs a non-empty list of patterns")
            continue
        for i, p in enumerate(pats):
            w = f"{name}[{i}]"
            try:
                re.compile(p, re.I)
            except re.error as e:
                err(path, f"{w}: does not compile in Python re: {e}")
                continue
            if "(?<=" in p or "(?<!" in p:
                err(path, f"{w}: look-behind is not allowed")
            if "(?P" in p or re.search(r"\(\?[aiLmsux]", p):
                err(path, f"{w}: Python-only group or inline flag")
            plain = re.sub(r"\\u[0-9a-fA-F]{4}|\\.", "", p)
            if any(ch.isupper() for ch in plain):
                err(path, f"{w}: upper-case letter; patterns run on lower-cased text")
            # JavaScript's \b only knows ASCII word characters, so \b next to a non-ASCII letter behaves differently.
            for m in re.finditer(r"\\b", p):
                before = p[m.start() - 1] if m.start() > 0 else ""
                after = p[m.end()] if m.end() < len(p) else ""
                for ch in (before, after):
                    if ch and ord(ch) > 127 and ch.isalpha():
                        err(path, f"{w}: \\b next to non-ASCII letter {ch!r} (not portable to JavaScript)")
            if re.search(p, "", re.I) is not None:
                err(path, f"{w}: matches the empty string")


# ------------------------------------------------------------------ main

def main():
    en_q = {s: load(QDIR / f"{s}.en.json") for s in SCENARIOS}
    en_strings = read_strings(XML_EN) or {}
    cues_src = load(CUES_EN) or {}
    cue_names = list((cues_src.get("cues") or {}).keys())
    if len(cue_names) != 16:
        err(CUES_EN, f"expected 16 cue names, found {len(cue_names)}")

    # every JSON file under localization/ parses and says draft: true
    for p in sorted(HERE.rglob("*.json")):
        d = load(p)
        if d is not None and d.get("draft") is not True:
            err(p, "draft must be true")

    # sources: English and German guide files
    src_en = {}
    for s in SCENARIOS:
        for lang in ("en", "de"):
            p = SRC / f"{s}.{lang}.json"
            g = load(p)
            if g is None:
                continue
            check_guide_schema(p, g, s, lang)
            for w, a, b, lab in text_pairs(g, g, G_TEXT_KEYS):
                check_source_text(p, w, b, lab)
            if lang == "en":
                src_en[s] = g
            elif s in src_en:
                d = first_diff(skeleton(src_en[s], G_TEXT_KEYS), skeleton({**g, "id": src_en[s]["id"]}, G_TEXT_KEYS))
                if d:
                    err(p, f"structure differs from English: {d}")
    op_en = load(SRC / "openers.en.json")
    for lang in ("en", "de"):
        p = SRC / f"openers.{lang}.json"
        o = load(p)
        if o is None:
            continue
        check_openers_schema(p, o)
        for w, _, b, lab in opener_pairs(o, o):
            check_source_text(p, w, b, lab)

    # translations
    for lang in LANGS:
        n = 0
        for s in SCENARIOS:
            p = HERE / lang / "questionnaire" / f"{s}.{lang}.json"
            q = load(p)
            if q is not None and en_q.get(s):
                n += 1
                if q.get("id") != f"{s}.{lang}":
                    err(p, f"id must be '{s}.{lang}'")
                en_sk = skeleton(en_q[s], Q_TEXT_KEYS)
                tr = {k: v for k, v in q.items() if k != "draft"}
                tr["id"] = en_q[s]["id"]
                d = first_diff(en_sk, skeleton(tr, Q_TEXT_KEYS))
                if d:
                    err(p, f"structure differs from English: {d}")
                for w, a, b, lab in text_pairs(en_q[s], q, Q_TEXT_KEYS):
                    check_text_pair(p, w, a, b, lab)
            p = HERE / lang / "guide" / f"{s}.{lang}.json"
            g = load(p)
            if g is not None and s in src_en:
                n += 1
                check_guide_schema(p, g, s, lang)
                d = first_diff(skeleton(src_en[s], G_TEXT_KEYS), skeleton({**g, "id": src_en[s]["id"]}, G_TEXT_KEYS))
                if d:
                    err(p, f"structure differs from English: {d}")
                for w, a, b, lab in text_pairs(src_en[s], g, G_TEXT_KEYS):
                    check_text_pair(p, w, a, b, lab)
        p = HERE / lang / "guide" / f"openers.{lang}.json"
        o = load(p)
        if o is not None and op_en is not None:
            n += 1
            check_openers_schema(p, o)
            for w, a, b, lab in opener_pairs(op_en, o):
                check_text_pair(p, w, a, b, lab)
        check_strings(lang, en_strings)
        check_cues(lang, cue_names)
        for extra in ("glossary.md", "REVIEW-NOTES.md"):
            if not (HERE / lang / extra).is_file():
                err(HERE / lang / extra, "missing")
        counts[lang] = len([f for f in (HERE / lang).rglob("*") if f.is_file()])

    if errors:
        print(f"FAIL: {len(errors)} problem(s)")
        for e in errors:
            print("  " + e)
        return 1
    print("OK: all checks passed (" + ", ".join(f"{k}: {v} files" for k, v in counts.items()) + ")")
    return 0


if __name__ == "__main__":
    sys.exit(main())
