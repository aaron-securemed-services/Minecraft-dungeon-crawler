#!/usr/bin/env python3
"""Builds the one-click Dungeon Crawl modpack (a Modrinth .mrpack file).

The pack lists Sodium, Iris, Fabric API and the Complementary Reimagined shader pack by their official
Modrinth download links (nothing of theirs is copied into the pack), adds the Dungeon Crawl jar, and
switches the shader on. Players open the .mrpack in the Modrinth App or Prism Launcher.

Usage: python3 tools/make_mrpack.py <dungeon-crawl.jar> <output.mrpack>
Needs network access to api.modrinth.com. Update the pinned versions below for a new Minecraft version.
"""
import json
import os
import re
import sys
import urllib.request
import zipfile

MINECRAFT = "26.3"
# Modrinth version ids, pinned so every copy of the pack installs the same files.
PINNED = {
    "fabric-api": "MkVuWdxf",                 # Fabric API 0.168.0+26.3 (what Dungeon Crawl is built against)
    "sodium": "bAZQdGpg",                     # Sodium 0.9.2 for 26.3 (the one Iris 1.11.7 asks for; 0.9.3 refuses Iris 1.11.x)
    "iris": "vTN4NRGW",                       # Iris 1.11.7 for 26.3
    "complementary-reimagined": "fokAwHpM",   # Complementary Reimagined r5.10.1 (works well on Macs)
}
CLIENT_ONLY = {"sodium", "iris", "complementary-reimagined"}


def version(vid):
    with urllib.request.urlopen(f"https://api.modrinth.com/v2/version/{vid}", timeout=60) as r:
        return json.load(r)


def main():
    jar, out = sys.argv[1], sys.argv[2]
    mod_version = re.search(r"dungeon-crawl-(.+)\.jar$", os.path.basename(jar)).group(1)
    props = dict(line.strip().split("=", 1) for line in open("gradle.properties") if "=" in line and not line.startswith("#"))
    files = []
    shader = None
    for project, vid in PINNED.items():
        v = version(vid)
        f = next((x for x in v["files"] if x["primary"]), v["files"][0])
        folder = "shaderpacks" if project == "complementary-reimagined" else "mods"
        if folder == "shaderpacks":
            shader = f["filename"]
        files.append({
            "path": f"{folder}/{f['filename']}",
            "hashes": {"sha1": f["hashes"]["sha1"], "sha512": f["hashes"]["sha512"]},
            "env": {"client": "required", "server": "unsupported" if project in CLIENT_ONLY else "required"},
            "downloads": [f["url"]],
            "fileSize": f["size"],
        })
        print(f"{project}: {v['version_number']} -> {f['filename']}")
    index = {
        "formatVersion": 1,
        "game": "minecraft",
        "versionId": mod_version,
        "name": "Dungeon Crawl",
        "summary": "Dungeon Crawl with Sodium, Iris and the Complementary Reimagined shaders, ready to play.",
        "files": files,
        "dependencies": {"minecraft": MINECRAFT, "fabric-loader": props["loader_version"]},
    }
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("modrinth.index.json", json.dumps(index, indent=2))
        z.write(jar, f"overrides/mods/{os.path.basename(jar)}")
        # Shaders on from the first start; players can switch them off in Video Settings > Shader Packs.
        z.writestr("overrides/config/iris.properties", f"enableShaders=true\nshaderPack={shader}\n")
    print("wrote", out)


if __name__ == "__main__":
    main()
