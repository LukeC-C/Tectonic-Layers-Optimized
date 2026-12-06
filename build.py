#!/usr/bin/env python3
"""Build Tectonic Layers Optimized from the original Tectonic Layers 2.0.1 jar.

Steps:
  1. Download tectoniclayers-2.0.1.jar from Modrinth and verify its SHA-1.
  2. Apply the bytecode patches in patcher/Patcher.java (method delegation and call-site redirects).
  3. Compile src/ (TLPerf helper + three rewritten mixins) against the patched classes.
  4. Bump the version in neoforge.mods.toml, add the license notice and the translations, and write the output jar.

Requirements: a JDK 21+ (javac/java on PATH or JAVA_HOME), and the Minecraft 1.21.1 /
NeoForge 21.1.x libraries. The easiest source for those is a Modrinth App install that has
launched a NeoForge 21.1.x profile at least once:

  python build.py --meta "%APPDATA%/ModrinthApp/meta" --neoforge 21.1.268 \
      --tectonic path/to/tectonic-3.0.28-neoforge-21.1.jar
"""
import argparse
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import urllib.request
import zipfile

ORIGINAL_URL = "https://cdn.modrinth.com/data/y1WLFJBb/versions/dOcBdcBW/tectoniclayers-2.0.1.jar"
ORIGINAL_SHA1 = "33fb1884055cb6b1cf355544a0cf426c385ef27e"
VERSION = "2.0.1-optimized.1"
MC_CLIENT = "net/minecraft/client/1.21.1-20240808.144430/client-1.21.1-20240808.144430-srg.jar"
ROOT = os.path.dirname(os.path.abspath(__file__))


def tool(name):
    home = os.environ.get("JAVA_HOME")
    if home:
        exe = os.path.join(home, "bin", name + (".exe" if os.name == "nt" else ""))
        if os.path.exists(exe):
            return exe
    found = shutil.which(name)
    if not found:
        sys.exit(f"{name} not found: install a JDK 21+ or set JAVA_HOME")
    return found


def library_path(base, name):
    parts = name.split(":")
    group, artifact, version = parts[0], parts[1], parts[2]
    classifier = "-" + parts[3] if len(parts) > 3 else ""
    ext = "jar"
    if "@" in version:
        version, ext = version.split("@")
    if "@" in classifier:
        classifier, ext = classifier.split("@")
    return os.path.join(base, *group.split("."), artifact, version, f"{artifact}-{version}{classifier}.{ext}")


def classpath(meta, neoforge):
    libs = os.path.join(meta, "libraries")
    version_json = os.path.join(meta, "versions", f"1.21.1-{neoforge}", f"1.21.1-{neoforge}.json")
    entries = [os.path.join(libs, *MC_CLIENT.split("/"))]
    with open(version_json, encoding="utf-8") as f:
        for lib in json.load(f)["libraries"]:
            path = library_path(libs, lib["name"])
            if path.endswith(".jar") and os.path.exists(path) and path not in entries:
                entries.append(path)
    missing = [p for p in entries[:1] if not os.path.exists(p)]
    if missing:
        sys.exit(f"missing Minecraft jar: {missing[0]} (launch the profile once in the Modrinth App)")
    return entries


def fetch_original(cache_dir):
    os.makedirs(cache_dir, exist_ok=True)
    path = os.path.join(cache_dir, "tectoniclayers-2.0.1.jar")
    if not os.path.exists(path):
        print("downloading", ORIGINAL_URL)
        req = urllib.request.Request(ORIGINAL_URL, headers={"User-Agent": "tectonic-layers-optimized-build"})
        with urllib.request.urlopen(req) as r, open(path, "wb") as f:
            shutil.copyfileobj(r, f)
    digest = hashlib.sha1(open(path, "rb").read()).hexdigest()
    if digest != ORIGINAL_SHA1:
        sys.exit(f"SHA-1 mismatch for original jar: {digest}")
    return path


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--meta", required=True, help="Modrinth App meta folder (contains libraries/ and versions/)")
    ap.add_argument("--neoforge", default="21.1.268")
    ap.add_argument("--tectonic", required=True, help="path to a Tectonic 3.x NeoForge 1.21.1 jar (compile-time only)")
    ap.add_argument("--out", default=os.path.join(ROOT, "build", f"tectoniclayers-{VERSION}.jar"))
    args = ap.parse_args()

    java, javac = tool("java"), tool("javac")
    cp = classpath(args.meta, args.neoforge) + [args.tectonic]
    work = tempfile.mkdtemp(prefix="tlopt-")
    classes, out_classes = os.path.join(work, "classes"), os.path.join(work, "out")
    os.makedirs(out_classes)

    original = fetch_original(os.path.join(ROOT, "build"))
    with zipfile.ZipFile(original) as z:
        z.extractall(classes)

    asm = [p for p in cp if os.sep + "ow2" + os.sep + "asm" + os.sep in p and "9." in p]
    subprocess.check_call([java, "-cp", os.pathsep.join(asm), os.path.join(ROOT, "patcher", "Patcher.java"), classes])

    sources = [os.path.join(d, f) for d, _, fs in os.walk(os.path.join(ROOT, "src")) for f in fs if f.endswith(".java")]
    subprocess.check_call([javac, "--release", "21", "-nowarn", "-proc:none", "-d", out_classes,
                           "-cp", os.pathsep.join([classes] + cp)] + sources)
    shutil.copytree(out_classes, classes, dirs_exist_ok=True)

    toml = os.path.join(classes, "META-INF", "neoforge.mods.toml")
    text = open(toml, encoding="utf-8", newline="").read()
    text = text.replace('version="2.0.1" #mandatory', f'version="{VERSION}" #mandatory', 1)
    marker = "Compatible with Tectonic.\n"
    text = text.replace(marker, marker + "This is a performance-optimized build of Tectonic Layers 2.0.1 by Pepitaaf "
                        "(https://modrinth.com/mod/tectonic-layers). Terrain output is unchanged.\n", 1)
    open(toml, "w", encoding="utf-8", newline="").write(text)
    shutil.copy(os.path.join(ROOT, "LICENSE-tectoniclayers.txt"), classes)

    # Translations: replace the original's placeholder en_us.json with the real language files.
    lang_dir = os.path.join(classes, "assets", "tectoniclayers", "lang")
    shutil.rmtree(lang_dir, ignore_errors=True)
    os.makedirs(lang_dir)
    for name in sorted(os.listdir(os.path.join(ROOT, "lang"))):
        if name.endswith(".json"):
            shutil.copy(os.path.join(ROOT, "lang", name), lang_dir)

    os.makedirs(os.path.dirname(os.path.abspath(args.out)), exist_ok=True)
    with zipfile.ZipFile(args.out, "w", zipfile.ZIP_DEFLATED) as z:
        z.write(os.path.join(classes, "META-INF", "MANIFEST.MF"), "META-INF/MANIFEST.MF")
        for d, _, fs in os.walk(classes):
            for f in sorted(fs):
                p = os.path.join(d, f)
                arc = os.path.relpath(p, classes).replace(os.sep, "/")
                if arc != "META-INF/MANIFEST.MF":
                    z.write(p, arc)
    shutil.rmtree(work, ignore_errors=True)
    print("wrote", args.out)


if __name__ == "__main__":
    main()
