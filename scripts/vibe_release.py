#!/usr/bin/env python3
"""Prepare Vibe's build metadata and validate publication order."""

import json
import os
from pathlib import Path
import re
import sys

VERSION = re.compile(r"(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)")


def load_metadata(path):
    data = json.loads(path.read_text(encoding="utf-8"))
    name = data["version_name"]
    code = data["version_code"]
    if not VERSION.fullmatch(name) or type(code) is not int or not 0 < code < 2_100_000_000:
        raise ValueError(f"Invalid Vibe version metadata: {path}")
    return data


def version_key(data):
    return tuple(int(number) for number in data["version_name"].split("."))


def prepare(path, published):
    baseline = load_metadata(path)
    name = os.environ["VIBE_VERSION"].strip()
    if not VERSION.fullmatch(name):
        raise ValueError("Enter a version like 1.0.1.")
    notes = [line.strip() for line in os.environ["VIBE_CHANGELOG"].splitlines() if line.strip()]
    if not notes:
        raise ValueError("Enter at least one change.")
    baseline["version_name"] = name
    if published:
        if version_key(baseline) <= version_key(published):
            raise ValueError("The new version must be higher than the published version.")
        baseline["version_code"] = max(baseline["version_code"], published["version_code"] + 1)
    baseline["changelog"] = notes
    path.write_text(json.dumps(baseline, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    load_metadata(path)


def validate(path, published):
    candidate = load_metadata(path)
    if "vibe-v" + candidate["version_name"] != os.environ["VIBE_TAG"]:
        raise ValueError("Release tag does not match the APK version metadata.")
    if published and (
        candidate["version_code"] < published["version_code"]
        or version_key(candidate) < version_key(published)
        or (
            candidate != published
            and (
                candidate["version_code"] == published["version_code"]
                or version_key(candidate) == version_key(published)
            )
        )
    ):
        raise ValueError("Build a new draft with a higher version and code before publishing.")


def main():
    command, metadata, previous = sys.argv[1:]
    previous = Path(previous)
    published = load_metadata(previous) if previous.is_file() else None
    {"prepare": prepare, "validate": validate}[command](Path(metadata), published)


if __name__ == "__main__":
    main()
