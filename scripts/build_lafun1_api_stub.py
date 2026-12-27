#!/usr/bin/env python3
"""Rebuild the compile-only LAFun1 API stub jar used when the real plugin jar is absent."""
from __future__ import annotations

import subprocess
import sys
import tempfile
from pathlib import Path


def main() -> int:
    root = Path(__file__).resolve().parents[1]
    source = root / "plugin" / "lafun1-api"
    output = root / "plugin" / "lib" / "lafun1-api-compile.jar"
    paper = next(Path.home().joinpath(".m2/repository/io/papermc/paper/paper-api").rglob("paper-api-1.21.4-R0.1-SNAPSHOT.jar"), None)
    if paper is None:
        print("paper-api jar not found in the local Maven repository", file=sys.stderr)
        return 1
    files = sorted(source.rglob("*.java"))
    if not files:
        print(f"no stub sources in {source}", file=sys.stderr)
        return 1
    output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        classes = Path(tmp)
        subprocess.check_call(
            ["javac", "--release", "21", "-cp", str(paper), "-d", str(classes), *[str(path) for path in files]]
        )
        subprocess.check_call(["jar", "cf", str(output), "-C", str(classes), "."])
    print(f"wrote {output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
