"""Record one short audition clip per candidate voice, so the team can choose by listening
(SPEC-v2.md 6.5). Developer tool; writes to tools/voice/samples/ (git-ignored), never to the app.

  python tools/voice/samples.py            # dry run: which clips, how many characters
  python tools/voice/samples.py --write    # call ElevenLabs

The text is step 1 of the sextortion guide (title + body). Same key, model and settings as
generate.py, so a sample sounds like the final clip would.
"""
import argparse
import json
import sys
import urllib.error
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import generate as g  # noqa: E402

OUT = Path(__file__).with_name("samples")

# Candidates proposed by the team on 2026-11-29: name, voice id, languages to audition.
CANDIDATES = [
    ("ramona", "yUy9CCX9brt8aPVvIWy3", ["de", "en"]),
    ("luise", "fMyxhh0AKDSSvBYRDhz7", ["de", "en"]),
    ("julia", "5XpnZmJA35ZNSAZfsjaz", ["de"]),
    ("ben-smile", "tqsaTjde7edL1GHtFchL", ["de", "en"]),
    ("alex", "Dm2pqleCzqJpMQgIh5nm", ["de"]),
    ("friend-next-door", "UtI8LSMMDNx2i47tnKLQ", ["de"]),
]


def sample_text(lang: str) -> str:
    step = json.loads((g.ASSETS / "guide" / f"sextortion.{lang}.json").read_text(encoding="utf-8"))["steps"][0]
    return f"{step['title']}. {step['body']}"


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--write", action="store_true", help="call ElevenLabs and write the clips (default: dry run)")
    args = ap.parse_args()

    config = json.loads(g.CONFIG.read_text(encoding="utf-8"))
    fmt = config["output_format"]
    api_key = g.api_key_from_env_or_file()
    if args.write and not api_key:
        print("Set ELEVENLABS_API_KEY in your environment or in .env at the repository root first.", file=sys.stderr)
        return 2

    jobs = [(name, vid, lang) for name, vid, langs in CANDIDATES for lang in langs]
    print(f"{len(jobs)} clips, {sum(len(sample_text(lang)) for _, _, lang in jobs)} characters")
    if not args.write:
        return 0

    OUT.mkdir(exist_ok=True)
    failed = 0
    for name, vid, lang in jobs:
        voice = dict(config["voices"][lang], voice_id=vid)
        try:
            audio = g.record(sample_text(lang), voice, api_key, fmt)
        except urllib.error.HTTPError as e:
            print(f"  failed ({e.code}) {name} {lang}: {e.read()[:300]!r}", file=sys.stderr)
            failed += 1
            continue
        except urllib.error.URLError as e:
            print(f"  failed {name} {lang}: {e.reason}", file=sys.stderr)
            failed += 1
            continue
        path = OUT / f"{name}.{lang}.mp3"
        path.write_bytes(audio)
        print(f"  {path.name}  {len(audio) // 1024} KB")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())
