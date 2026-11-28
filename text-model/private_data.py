"""Location of the private dataset repository (Geoshua/child-safety-app-data).

It holds the hand-written phrase bank and the threat / warning-sign test chats.
They are kept out of this repository on purpose. Clone the private repository
next to this one, or point CSA_PRIVATE_DATA at it.
"""
import os
from pathlib import Path

PRIVATE = Path(os.environ.get("CSA_PRIVATE_DATA") or Path(__file__).resolve().parents[2] / "child-safety-app-data")


def require(name: str) -> Path:
    path = PRIVATE / name
    if not path.exists():
        raise SystemExit(
            f"Missing private data: {path}\n"
            "Clone Geoshua/child-safety-app-data next to this repository "
            "or set CSA_PRIVATE_DATA to its path."
        )
    return path
