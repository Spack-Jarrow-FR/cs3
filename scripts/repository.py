#!/usr/bin/env python3
"""Validate CS3 packages and generate the public Cloudstream catalogue (stdlib only)."""
import argparse
import hashlib
import json
from pathlib import Path, PurePosixPath
import re
import subprocess
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1]
ID = re.compile(r"[A-Za-z][A-Za-z0-9_]{0,63}\Z")
TYPES = {"Movie", "TvSeries", "Cartoon", "Anime", "AnimeMovie", "OVA", "Torrent", "Documentary", "AsianDrama", "Live", "NSFW", "Others", "Music", "AudioBook", "CustomMedia"}

def require(condition, message):
    if not condition:
        raise ValueError(message)

def read_json(path):
    return json.loads(path.read_text(encoding="utf-8"))

def previous_catalogue(ref):
    if not ref or set(ref) == {"0"}:
        return []
    result = subprocess.run(["git", "show", f"{ref}:plugins.json"], cwd=ROOT,
                            capture_output=True, text=True)
    require(result.returncode == 0, f"Cannot read baseline {ref}:plugins.json: {result.stderr.strip()}")
    return json.loads(result.stdout)

def generate(base_ref=None):
    config = read_json(ROOT / "repository.json")
    for key in ("owner", "repository", "branch"):
        require(re.fullmatch(r"[A-Za-z0-9_.-]+", config[key]), f"Invalid repository {key}")
    base = f"https://raw.githubusercontent.com/{config['owner']}/{config['repository']}/{config['branch']}"
    entries, sums, ids, binaries = [], [], set(), set()
    descriptors = sorted((ROOT / "plugins").glob("*/plugin.json"))
    require(bool(descriptors), "No plugins registered")
    for descriptor in descriptors:
        meta = read_json(descriptor)
        pid = meta["internalName"]
        require(isinstance(pid, str) and ID.fullmatch(pid), f"Invalid internalName: {pid}")
        require(pid.casefold() not in ids, f"Duplicate identifier: {pid}")
        ids.add(pid.casefold())
        require(descriptor.parent.name == pid, f"Directory must match internalName: {descriptor}")
        require(type(meta["version"]) is int and meta["version"] > 0, f"Invalid version: {pid}")
        require(type(meta["status"]) is int and meta["status"] in (0, 1, 2, 3), f"Invalid status: {pid}")
        require(isinstance(meta["name"], str) and meta["name"].strip(), f"Missing display name: {pid}")
        require(isinstance(meta["authors"], list) and meta["authors"] and all(isinstance(x,str) and x.strip() for x in meta["authors"]), f"Missing authors: {pid}")
        require(isinstance(meta["description"], str), f"Invalid description: {pid}")
        require(isinstance(meta["language"], str) and re.fullmatch(r"[a-z]{2,3}(?:-[A-Za-z0-9]+)*", meta["language"]), f"Invalid language: {pid}")
        require(isinstance(meta["tvTypes"], list) and meta["tvTypes"] and all(x in TYPES for x in meta["tvTypes"]), f"Invalid tvTypes: {pid}")
        source = PurePosixPath(meta["sourceDirectory"])
        require(source.as_posix() == f"sources/{pid}" and (ROOT / source).is_dir(), f"Missing canonical sources: {pid}")
        require((descriptor.parent / "README.md").is_file(), f"Missing plugin validation notes: {pid}")
        binary = descriptor.parent / f"{pid}.cs3"
        require(binary.is_file() and not binary.is_symlink(), f"Missing regular CS3 file: {pid}")
        data = binary.read_bytes()
        with zipfile.ZipFile(binary) as package:
            names = package.namelist()
            require(len(names) == len(set(names)), f"Duplicate ZIP entries: {pid}")
            require(all(not PurePosixPath(n).is_absolute() and ".." not in PurePosixPath(n).parts and "\\" not in n for n in names), f"Unsafe ZIP paths: {pid}")
            require(package.testzip() is None, f"Corrupt ZIP: {pid}")
            manifest = json.loads(package.read("manifest.json"))
            require(manifest.get("name") == pid, f"Manifest name differs from internalName: {pid}")
            require(type(manifest.get("version")) is int and manifest["version"] == meta["version"], f"Manifest version mismatch: {pid}")
            require(isinstance(manifest.get("pluginClassName"), str) and bool(manifest["pluginClassName"].strip()), f"Missing entry class: {pid}")
            require(package.read("classes.dex").startswith(b"dex\n"), f"Missing or invalid classes.dex: {pid}")
        rel = binary.relative_to(ROOT).as_posix()
        binaries.add(rel)
        sha = hashlib.sha256(data).hexdigest()
        sums.append(f"{sha}  {rel}\n")
        entries.append({"url": f"{base}/{rel}", **{k: meta[k] for k in ("status", "version", "name", "internalName", "authors", "description", "tvTypes", "language")}, "apiVersion": 1, "repositoryUrl": f"https://github.com/{config['owner']}/{config['repository']}", "iconUrl": None, "fileSize": len(data), "fileHash": f"sha256-{sha}"})
    actual = {p.relative_to(ROOT).as_posix() for p in (ROOT / "plugins").rglob("*.cs3")}
    require(actual == binaries, f"Unregistered binaries: {sorted(actual - binaries)}")
    for alias, target in sorted(config.get("legacyAliases", {}).items()):
        require(alias == PurePosixPath(alias).name and alias.endswith(".cs3") and target in binaries, "Invalid legacy alias")
        require((ROOT / alias).is_file() and (ROOT / alias).read_bytes() == (ROOT / target).read_bytes(), f"Stale legacy alias: {alias}")
        sums.append(f"{hashlib.sha256((ROOT / alias).read_bytes()).hexdigest()}  {alias}\n")
    current = {e["internalName"]: e for e in entries}
    for old in previous_catalogue(base_ref):
        pid = old["internalName"]
        require(pid in current, f"Existing plugin removed: {pid}; disable with status=0 instead")
        new = current[pid]
        require(new["version"] >= old["version"], f"Version downgrade: {pid}")
        require(new["fileHash"] == old.get("fileHash") or new["version"] > old["version"], f"Changed binary requires a version increase: {pid}")
    repo = {"name": config["name"], "description": config["description"], "manifestVersion": 1, "pluginLists": [f"{base}/plugins.json"], "iconUrl": None}
    dump = lambda value: json.dumps(value, ensure_ascii=False, indent=2) + "\n"
    return {"repo.json": dump(repo), "plugins.json": dump(entries), "SHA256SUMS.txt": "".join(sorted(sums))}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Compare generated files without writing")
    parser.add_argument("--base-ref", help="Existing Git ref or commit used to prevent removals and unversioned binary changes")
    args = parser.parse_args()
    try:
        files = generate(args.base_ref)
        for name, content in files.items():
            path = ROOT / name
            if args.check:
                require(path.is_file() and path.read_text(encoding="utf-8") == content, f"Stale generated file: {name}; run python3 scripts/repository.py")
            else:
                path.write_text(content, encoding="utf-8")
        print(f"Catalogue {'verified' if args.check else 'generated'}: {len(read_json(ROOT / 'plugins.json'))} plugin(s)")
    except (ValueError, KeyError, TypeError, OSError, zipfile.BadZipFile) as error:
        print(f"ERROR: {error}", file=sys.stderr)
        return 1
    return 0

if __name__ == "__main__":
    sys.exit(main())
