#!/usr/bin/env python3
"""Build a real Android .cs3 with Kotlin and D8 (Python 3 + JDK 17+ required)."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parent
TOOLS = ROOT / ".tools"
BUILD = ROOT / ".build"


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    TOOLS.mkdir(exist_ok=True)
    BUILD.mkdir(exist_ok=True)
    for item in json.loads((ROOT / "dependencies.lock.json").read_text()):
        destination = TOOLS / item["file"]
        if not destination.exists() or digest(destination) != item["sha256"]:
            print("Téléchargement :", item["file"], flush=True)
            with urllib.request.urlopen(item["url"], timeout=120) as response:
                destination.write_bytes(response.read())
            if digest(destination) != item["sha256"]:
                raise RuntimeError("La dépendance a changé : " + item["file"] + ". Vérifier la nouvelle version avant de mettre à jour le verrou.")
    with zipfile.ZipFile(TOOLS / "cs-library.aar") as archive:
        (TOOLS / "cs-library.jar").write_bytes(archive.read("classes.jar"))
    java = shutil.which("java")
    if not java:
        raise RuntimeError("Installer un JDK 17 ou plus récent, puis relancer python3 build.py.")
    java = Path(java).resolve()
    java_home = java.parent.parent
    env = dict(os.environ)
    if os.name != "nt":
        env["LD_LIBRARY_PATH"] = str(java_home / "lib") + os.pathsep + env.get("LD_LIBRARY_PATH", "")

    def run(arguments):
        subprocess.run([str(java), "-Xmx1g", "-Djava.io.tmpdir=" + str(BUILD), *arguments], check=True, env=env)

    classes = BUILD / "classes"
    dex = BUILD / "dex"
    shutil.rmtree(classes, ignore_errors=True)
    shutil.rmtree(dex, ignore_errors=True)
    classes.mkdir()
    dex.mkdir()
    dependencies = ["cs-library.jar", "classes.jar", "android.jar", "json.jar", "kotlin-stdlib.jar", "nicehttp.jar", "jsoup.jar", "coroutines.jar", "okhttp.jar", "jackson-annotations.jar", "annotations.jar"]
    classpath = os.pathsep.join(str(TOOLS / item) for item in dependencies)
    compiler = os.pathsep.join(str(path) for path in TOOLS.glob("*.jar"))
    run(["-cp", compiler, "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler",
         "-no-stdlib", "-no-reflect", "-language-version", "1.9", "-api-version", "1.9",
         "-jvm-target", "1.8", "-Xskip-metadata-version-check", "-Xlambdas=class",
         "-Xno-call-assertions", "-Xno-param-assertions", "-Xno-receiver-assertions",
         "-classpath", classpath, "-d", str(classes),
         *map(str, sorted((ROOT / "src/main/kotlin").rglob("*.kt")))])
    class_jar = BUILD / "provider.jar"
    with zipfile.ZipFile(class_jar, "w", zipfile.ZIP_DEFLATED) as archive:
        for path in sorted(classes.rglob("*")):
            if path.is_file():
                archive.write(path, path.relative_to(classes).as_posix())
    arguments = ["-cp", str(TOOLS / "r8.jar"), "com.android.tools.r8.D8", "--min-api", "21",
                 "--lib", str(TOOLS / "android.jar"), "--lib", str(java_home)]
    for dependency in dependencies:
        if dependency != "android.jar":
            arguments.extend(["--classpath", str(TOOLS / dependency)])
    run([*arguments, "--output", str(dex), str(class_jar)])
    manifest = {"pluginClassName": "com.coflixgold.CoflixGoldPlugin", "name": "CoflixGold", "version": 18, "requiresResources": False}
    output = BUILD / "CoflixGold.cs3"
    with zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as archive:
        archive.write(dex / "classes.dex", "classes.dex")
        archive.writestr("manifest.json", json.dumps(manifest))
    print("Extension créée :", output)
    print("SHA-256 :", digest(output))


if __name__ == "__main__":
    main()
