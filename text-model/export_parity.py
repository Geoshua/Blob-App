"""Write the fixtures that keep the Kotlin port of the rule layer equal to rules.py.

For every persona chat: the cues of each message from the other party, and the rule
scores of each sliding window over those messages. The Android unit test RuleParityTest
replays them.

  public chats  -> android/app/src/test/resources/parity_public.jsonl
  private chats -> <private repo>/parity_private.jsonl (the test reads it when present)
"""
import json
from pathlib import Path

import private_data
from rules import message_cues, score_window

ROOT = Path(__file__).parent
WINDOW = json.loads((ROOT / "thresholds.json").read_text())["window_messages"]


def export(files, out: Path) -> int:
    n = 0
    with out.open("w", encoding="utf-8") as f:
        for path in sorted(files):
            for line in path.read_text(encoding="utf-8").splitlines():
                if not line.strip():
                    continue
                chat = json.loads(line)
                texts = [m["text"] for m in chat["messages"] if m.get("from") == "other"]
                windows = []
                for end in range(1, len(texts) + 1):
                    w = [{"from": "other", "text": t} for t in texts[max(0, end - WINDOW):end]]
                    s = score_window(w)
                    windows.append([s["sextortion"], s["blackmail"], s["grooming"]])
                f.write(json.dumps({
                    "id": chat["conv_id"],
                    "texts": texts,
                    "cues": [sorted(message_cues(t)) for t in texts],
                    "windows": windows,
                }, ensure_ascii=False) + "\n")
                n += 1
    return n


if __name__ == "__main__":
    pub = ROOT.parent / "android/app/src/test/resources/parity_public.jsonl"
    pub.parent.mkdir(parents=True, exist_ok=True)
    print("public:", export((ROOT / "eval/personas").glob("*.jsonl"), pub), "chats ->", pub)
    if (private_data.PRIVATE / "personas").exists():
        priv = private_data.PRIVATE / "parity_private.jsonl"
        print("private:", export((private_data.PRIVATE / "personas").glob("*.jsonl"), priv), "chats ->", priv)
