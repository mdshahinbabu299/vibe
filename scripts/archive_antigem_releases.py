#!/usr/bin/env python3
"""Archive the original APKs and restore the downloadable Linux and render bundles."""

import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
from tempfile import TemporaryDirectory


UPSTREAM = "antigem/antigem"
SUPPORT_RELEASES = {"rootfs-v2", "render-v1"}
STAMP = "Original AntiGem release archived for Vibe."


def run(*command):
    return subprocess.check_output(command, text=True).strip()


def releases(repo):
    pages = json.loads(run("gh", "api", "--paginate", "--slurp", f"repos/{repo}/releases?per_page=100"))
    return {entry["tag_name"]: entry for page in pages for entry in page}


def check_asset(asset, path):
    with path.open("rb") as payload:
        actual = "sha256:" + hashlib.file_digest(payload, "sha256").hexdigest()
    if asset.get("digest") and asset["digest"] != actual:
        raise RuntimeError(f"SHA-256 mismatch for {path.name}")
    if asset["size"] != path.stat().st_size:
        raise RuntimeError(f"File size mismatch for {path.name}")
    return actual


def download(asset, directory):
    name = asset["name"]
    if not re.fullmatch(r"[A-Za-z0-9_.-]+", name) or name in {".", ".."}:
        raise ValueError(f"Unsupported archive asset name: {name}")
    path = directory / name
    subprocess.run(
        ["curl", "--fail", "--location", "--silent", "--show-error", "--retry", "3",
         "--output", str(path), asset["browser_download_url"]],
        check=True,
    )
    return path, check_asset(asset, path)


def copy_release(repo, source, destination, assets, include_source):
    tag = source["tag_name"]
    if not re.fullmatch(r"[A-Za-z0-9_.-]+", tag) or tag.startswith("-"):
        raise ValueError(f"Unsupported release tag: {tag}")
    print(f"Archiving {tag}", flush=True)
    if destination:
        if STAMP not in (destination.get("body") or ""):
            raise RuntimeError(f"Existing {tag} release does not belong to this archive.")
    else:
        notes = f"{STAMP}\n\nUpstream: {source['html_url']}\n\n{source.get('body') or ''}"
        command = [
            "gh", "release", "create", tag, "--repo", repo, "--draft", "--latest=false",
            "--title", source.get("name") or tag, "--notes", notes,
        ]
        if source["prerelease"]:
            command += ["--prerelease"]
        if not include_source:
            command += ["--verify-tag"]
        run(*command)
        destination = releases(repo)[tag]

    existing = {asset["name"]: asset for asset in destination["assets"]}
    with TemporaryDirectory() as temp:
        directory = Path(temp)
        for asset in assets:
            current = existing.get(asset["name"])
            if current and current["size"] == asset["size"]:
                if asset.get("digest") and asset["digest"] == current.get("digest"):
                    continue
                if not asset.get("digest") and current.get("digest"):
                    path, digest = download(asset, directory)
                    if digest == current["digest"]:
                        path.unlink()
                        continue
            if not destination["draft"]:
                raise RuntimeError(f"Published archive {tag} needs review: {asset['name']}")
            path, digest = download(asset, directory)
            run("gh", "release", "upload", tag, str(path), "--repo", repo, "--clobber")
            uploaded = {item["name"]: item for item in releases(repo)[tag]["assets"]}[asset["name"]]
            if uploaded["size"] != asset["size"] or (uploaded.get("digest") and uploaded["digest"] != digest):
                raise RuntimeError(f"Uploaded payload did not match: {tag}/{asset['name']}")
            path.unlink()
        if include_source and tag not in SUPPORT_RELEASES and "AntiGem-source.tar.gz" not in existing:
            if not destination["draft"]:
                raise RuntimeError(f"Published archive {tag} is missing source.")
            source_tar = directory / "AntiGem-source.tar.gz"
            run("git", "archive", "--format=tar.gz", f"--output={source_tar}", f"refs/tags/{tag}")
            run("gh", "release", "upload", tag, str(source_tar), "--repo", repo)

    if destination["draft"]:
        run("gh", "release", "edit", tag, "--repo", repo, "--draft=false", "--latest=false")


def main():
    repo = os.environ["VIBE_RELEASE_REPO"]
    if repo.casefold() == UPSTREAM.casefold():
        raise ValueError("The archive destination must be the Vibe release repository.")
    separate_source = repo.casefold() != os.environ["GITHUB_REPOSITORY"].casefold()
    original = releases(UPSTREAM)
    destination = releases(repo)
    newest_first = sorted(original.values(), key=lambda release: release["published_at"] or "", reverse=True)
    latest_apk = next(
        (release for release in newest_first if not release["draft"]
         and any(asset["name"].lower().endswith(".apk") for asset in release["assets"])),
        None,
    )
    ordered = sorted(
        newest_first,
        key=lambda release: 0 if release is latest_apk else 1 if release["tag_name"] in SUPPORT_RELEASES else 2,
    )
    for release in ordered:
        tag = release["tag_name"]
        assets = [
            asset for asset in release["assets"]
            if tag in SUPPORT_RELEASES or asset["name"].lower().endswith(".apk")
        ]
        if assets and not release["draft"]:
            copy_release(repo, release, destination.get(tag), assets, separate_source)


if __name__ == "__main__":
    main()
