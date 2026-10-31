#!/usr/bin/env python3
"""Run parser regression checks after build.py, without extra network requests."""
from pathlib import Path
import os
import shutil
import subprocess

root = Path(__file__).resolve().parent
tools = root / ".tools"
build = root / ".build"
java = Path(shutil.which("java") or "java").resolve()
env = dict(os.environ)
if os.name != "nt":
    env["LD_LIBRARY_PATH"] = str(java.parent.parent / "lib") + os.pathsep + env.get("LD_LIBRARY_PATH", "")
cp = os.pathsep.join(str(p) for p in tools.glob("*.jar"))
testcp = os.pathsep.join(str(p) for p in [build / "classes", tools / "kotlin-stdlib.jar", tools / "jsoup.jar", tools / "json.jar", tools / "annotations.jar", tools / "coroutines.jar"])
subprocess.run([str(java), "-Djava.io.tmpdir=" + str(build), "-cp", cp,
                "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-no-stdlib", "-no-reflect", "-jvm-target", "1.8",
                "-classpath", testcp, "-d", str(build / "test-classes"), str(root / "tests/ParserChecks.kt"), str(root / "tests/PreparationChecks.kt"), str(root / "tests/SessionStoreChecks.kt"), str(root / "tests/LanguageChecks.kt")], check=True, env=env)
subprocess.run([str(java), "-cp", str(build / "test-classes") + os.pathsep + testcp,
                "com.coflixgold.ParserChecksKt", str(root / "tests/fixtures")], check=True, env=env)

subprocess.run([str(java), "-cp", str(build / "test-classes") + os.pathsep + testcp,
                "com.coflixgold.PreparationChecksKt"], check=True, env=env)

subprocess.run([str(java), "-cp", str(build / "test-classes") + os.pathsep + testcp,
                "com.coflixgold.SessionStoreChecksKt"], check=True, env=env)

subprocess.run([str(java), "-cp", str(build / "test-classes") + os.pathsep + testcp,
                "com.coflixgold.LanguageChecksKt"], check=True, env=env)
