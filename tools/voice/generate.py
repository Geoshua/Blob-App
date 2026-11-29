"""Record the voice-over clips of the check-in dialog with ElevenLabs (SPEC-v2.md 6.4).

Developer tool; nothing here ships. The app only plays the MP3 files this writes into
android/app/src/main/assets/voice/ and never calls ElevenLabs itself.

  python tools/voice/generate.py                 # dry run: what would be recorded, how many characters
  python tools/voice/generate.py --write         # record missing clips for every configured language
  python tools/voice/generate.py --write --lang de

The API key is read from the environment variable ELEVENLABS_API_KEY, or, if that is not set,
from a line ELEVENLABS_API_KEY=... in the file .env at the repository root (git-ignored; never
put the key in any other file). Voices and settings are in tools/voice/voices.json.

Only the texts listed under "voiced" in voices.json get a clip (see dialog_texts for the
place names). Voice is an extra: calming lines only, no questions, no instructions, no phone
numbers. Check with --list before recording.

A clip is found by its text: key = SHA-256 of the trimmed text (same as VoiceKey.kt). So
- the same sentence in two places is recorded once,
- changed wording has a new key and is recorded again; the old clip is deleted,
- changing the voice or its settings re-records everything for that language.
"""
import argparse
import fnmatch
import hashlib
import json
import os
import sys
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "android" / "app" / "src" / "main" / "assets"
VOICE = ASSETS / "voice"
MANIFEST = VOICE / "manifest.json"
CONFIG = Path(__file__).with_name("voices.json")
API = "https://api.elevenlabs.io/v1/text-to-speech/{voice}?output_format={fmt}"


def api_key_from_env_or_file() -> str:
    """The environment variable wins; otherwise the git-ignored .env at the repository root."""
    value = os.environ.get("ELEVENLABS_API_KEY", "").strip()
    env_file = ROOT / ".env"
    if value or not env_file.exists():
        return value
    for line in env_file.read_text(encoding="utf-8-sig").splitlines():
        line = line.strip()
        if line.startswith("export "):
            line = line[len("export "):].lstrip()
        name, sep, rest = line.partition("=")
        if sep and name.strip() == "ELEVENLABS_API_KEY":
            return rest.strip().strip("\"'")
    return ""


def key(text: str) -> str:
    return hashlib.sha256(text.strip().encode("utf-8")).hexdigest()


def dialog_texts(lang: str) -> list:
    """Every text of the dialog in this language as (place, text). The place says where the text
    sits, the same in every language, so voices.json can name what is voiced:
      questionnaire/<scenario>/<node id>/text        a question
      questionnaire/<scenario>/<node id>/answer/<n>  an answer button
      questionnaire/<scenario>/<OUTCOME>/<n>         line n of an ending (ALL_OK, UNSURE, NEEDS_HELP)
      guide/<scenario>/<step id>/<field>             title, body, extra or front_title of a step
      guide/<scenario>/topic/<topic id>/<field>      title or body of a side topic
      guide/openers/<key>                            yes, no, unsure, no_end, finished
      guide/openers/opener/<scenario>                the Urgent opener
    """
    out = []
    for path in sorted((ASSETS / "questionnaire").glob(f"*.{lang}.json")):
        scenario = path.name.split(".")[0]
        for node_id, node in json.loads(path.read_text(encoding="utf-8"))["nodes"].items():
            if "outcome" in node:
                out += [(f"questionnaire/{scenario}/{node['outcome']}/{i}", t) for i, t in enumerate(node.get("lines", []))]
            else:
                out.append((f"questionnaire/{scenario}/{node_id}/text", node["text"]))
                out += [(f"questionnaire/{scenario}/{node_id}/answer/{i}", a["label"]) for i, a in enumerate(node["answers"])]
    for path in sorted((ASSETS / "guide").glob(f"*.{lang}.json")):
        scenario = path.name.split(".")[0]
        doc = json.loads(path.read_text(encoding="utf-8"))
        if "openers" in doc:
            out += [(f"guide/openers/{k}", doc[k]) for k in ("yes", "no", "unsure", "no_end", "finished")]
            out += [(f"guide/openers/opener/{s}", t) for s, t in doc["openers"].items()]
            continue
        for step in doc["steps"]:
            out += [(f"guide/{scenario}/{step['id']}/title", step["title"]), (f"guide/{scenario}/{step['id']}/body", step["body"])]
            if "extra" in step:
                out.append((f"guide/{scenario}/{step['id']}/extra", step["extra"]["text"]))
            if "front_title" in step:
                out.append((f"guide/{scenario}/{step['id']}/front_title", step["front_title"]))
        for topic in doc.get("topics", []):
            out += [(f"guide/{scenario}/topic/{topic['id']}/title", topic["title"]), (f"guide/{scenario}/topic/{topic['id']}/body", topic["body"])]
    return out


def voiced_texts(lang: str, patterns: list) -> list:
    """The texts that get a voice clip: only those whose place matches a pattern of "voiced" in
    voices.json. Voice is an extra, chosen line by line; everything else stays text only."""
    seen, unique = set(), []
    for place, text in dialog_texts(lang):
        text = text.strip()
        if text and text not in seen and any(fnmatch.fnmatchcase(place, p) for p in patterns):
            seen.add(text)
            unique.append(text)
    return unique


# Invisible direction marks keep "116 111" left-to-right in Arabic and Persian text; they are not to be spoken.
DIRECTION_MARKS = dict.fromkeys(map(ord, "‎‏‪‫‬‭‮⁦⁧⁨⁩"))


def record(text: str, voice: dict, api_key: str, fmt: str) -> bytes:
    body = {"text": text.translate(DIRECTION_MARKS), "model_id": voice["model"], "voice_settings": voice.get("settings", {})}
    request = urllib.request.Request(
        API.format(voice=voice["voice_id"], fmt=fmt),
        data=json.dumps(body).encode("utf-8"),
        headers={"xi-api-key": api_key, "Content-Type": "application/json", "Accept": "audio/mpeg"},
    )
    with urllib.request.urlopen(request, timeout=120) as response:
        return response.read()


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--write", action="store_true", help="call ElevenLabs and write the clips (default: dry run)")
    ap.add_argument("--lang", action="append", help="only this language (repeatable)")
    ap.add_argument("--list", action="store_true", help="print the texts that get a clip")
    args = ap.parse_args()

    config = json.loads(CONFIG.read_text(encoding="utf-8"))
    fmt = config["output_format"]
    manifest = json.loads(MANIFEST.read_text(encoding="utf-8")) if MANIFEST.exists() else {"version": 1, "languages": {}}
    languages = args.lang or sorted(config["voices"])
    api_key = api_key_from_env_or_file()
    if args.write and not api_key:
        print("Set ELEVENLABS_API_KEY in your environment or in .env at the repository root first.", file=sys.stderr)
        return 2

    failed = 0
    for lang in languages:
        voice = config["voices"].get(lang)
        texts = voiced_texts(lang, config.get("voiced", []))
        if args.list:
            print(f"{lang}:")
            for t in texts:
                print(f"  {t}")
        if not texts:
            print(f"{lang}: no questionnaire or guide files in the app yet, skipped")
            continue
        if not voice or not voice.get("voice_id"):
            print(f"{lang}: {len(texts)} texts, {sum(map(len, texts))} characters; no voice_id in voices.json yet, skipped")
            continue
        # The clip also depends on the voice: a different voice or setting means a new recording.
        voice_hash = hashlib.sha256(json.dumps([voice, fmt], sort_keys=True).encode("utf-8")).hexdigest()[:16]
        old = manifest["languages"].get(lang, {})
        entries, todo = {}, []
        for text in texts:
            k = key(text)
            have = old.get(k)
            if have and have.get("voice") == voice_hash and (VOICE / have["file"]).exists():
                entries[k] = have
            else:
                todo.append((k, text))
        chars = sum(len(t) for _, t in todo)
        print(f"{lang}: {len(texts)} texts, {len(texts) - len(todo)} recorded, {len(todo)} to record ({chars} characters)")
        if not args.write:
            continue

        (VOICE / lang).mkdir(parents=True, exist_ok=True)
        for i, (k, text) in enumerate(todo, 1):
            try:
                audio = record(text, voice, api_key, fmt)
            except urllib.error.HTTPError as e:
                print(f"  failed ({e.code}): {text[:60]!r}: {e.read()[:200]!r}", file=sys.stderr)
                failed += 1
                continue
            except urllib.error.URLError as e:
                print(f"  failed: {text[:60]!r}: {e.reason}", file=sys.stderr)
                failed += 1
                continue
            file = f"{lang}/{k[:16]}.mp3"
            (VOICE / file).write_bytes(audio)
            entries[k] = {"file": file, "voice": voice_hash, "draft": bool(voice.get("draft", True))}
            print(f"  {i}/{len(todo)} {text[:60]!r}")
        # Clips whose text no longer exists are removed, so stale audio cannot ship.
        keep = {e["file"] for e in entries.values()}
        for stale in (VOICE / lang).glob("*.mp3"):
            if f"{lang}/{stale.name}" not in keep:
                stale.unlink()
        manifest["languages"][lang] = entries
        MANIFEST.write_text(json.dumps(manifest, indent=1, sort_keys=True) + "\n", encoding="utf-8")

    if failed:
        print(f"{failed} clips failed. Run again to retry them; VoiceManifestTest fails until every text has a clip.", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
