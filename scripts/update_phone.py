"""Re-sign the current green main APK locally and update one authorized device."""
import argparse
import json
import os
import re
import time
from pathlib import Path
import subprocess
import tempfile

REPO = "lukedesando/spotify-youtube-music-converter"


def gh(*args):
    return subprocess.check_output(["gh", *args], text=True).strip()


def main_sha():
    return gh("api", f"repos/{REPO}/commits/main", "--jq", ".sha")


def current_run(sha):
    runs = json.loads(gh(
        "run", "list", "--repo", REPO, "--workflow", "ci.yml",
        "--branch", "main", "--commit", sha, "--limit", "30",
        "--json", "databaseId,number,headSha,headBranch,event,conclusion",
    ))
    for run in runs:
        if (run["headSha"] == sha and run["headBranch"] == "main"
                and run["event"] in ("push", "workflow_dispatch")
                and run["conclusion"] == "success"):
            return str(run["databaseId"]), int(run["number"]) + 1
    return None


PACKAGE = "com.lukedesando.spotifyyoutubemusiclinker"


def installed_version(adb):
    info = subprocess.check_output([*adb, "shell", "dumpsys", "package", PACKAGE],
                                   text=True, errors="replace", timeout=20)
    match = re.search(r"\bversionCode=(\d+)", info)
    if not match:
        raise RuntimeError("Cannot confirm an existing converter installation.")
    return int(match[1])


def validate_apk(aapt, apk, expected):
    info = subprocess.check_output([str(aapt), "dump", "badging", str(apk)],
                                   text=True, errors="replace", timeout=20)
    match = re.search(r"^package: name='([^']+)' versionCode='(\d+)'", info, re.M)
    if not match or match.groups() != (PACKAGE, str(expected)):
        raise RuntimeError("Unexpected APK package or version. Refusing to sign.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", help="ADB serial if more than one device is connected")
    parser.add_argument("--watch", action="store_true",
                        help="Install new successful main builds every 30 seconds until Ctrl+C")
    args = parser.parse_args()
    if args.watch and not args.serial:
        parser.error("--watch requires --serial to pin the target phone")
    sdk = Path(os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT")
               or Path.home() / "AppData/Local/Android/Sdk")
    key = Path.home() / ".android/debug.keystore"
    jars = [p for p in sdk.glob("build-tools/*/lib/apksigner.jar")
            if all(part.isdigit() for part in p.parents[1].name.split("."))]
    if not key.is_file() or not jars:
        raise SystemExit("Need the original ~/.android/debug.keystore and Android SDK build-tools.")
    jar = max(jars, key=lambda p: tuple(map(int, p.parents[1].name.split("."))))
    signer = ["java", "-jar", str(jar)]
    adb = [str(sdk / "platform-tools" / ("adb.exe" if os.name == "nt" else "adb"))]
    if args.serial:
        adb.extend(["-s", args.serial])
    aapt = jar.parents[1] / ("aapt.exe" if os.name == "nt" else "aapt")
    while True:
        try:
            update(adb, signer, aapt, key)
        except (RuntimeError, subprocess.SubprocessError, OSError, ValueError) as exc:
            if not args.watch:
                raise SystemExit(str(exc)) from exc
            print(f"Waiting to retry: {exc}", flush=True)
        if not args.watch:
            return
        time.sleep(30)


def update(adb, signer, aapt, key):
    sha = main_sha()
    build = current_run(sha)
    if not build:
        raise RuntimeError("No successful CI build for current main. Check GitHub Actions.")
    run, version = build
    if installed_version(adb) >= version:
        print(f"Already up to date for {sha[:8]}.", flush=True)
        return
    print(f"Updating from {REPO} main {sha}, run {run}")
    with tempfile.TemporaryDirectory() as folder:
        gh("run", "download", run, "--repo", REPO, "--name", "converter-debug",
           "--dir", folder)
        apk = Path(folder) / "app-debug.apk"
        signed = Path(folder) / "update.apk"
        validate_apk(aapt, apk, version)
        subprocess.run([*signer, "sign", "--ks", key, "--ks-key-alias", "androiddebugkey",
                        "--ks-pass", "pass:android", "--key-pass", "pass:android",
                        "--out", signed, apk], check=True)
        subprocess.run([*signer, "verify", "--print-certs", signed], check=True)
        if main_sha() != sha:
            raise RuntimeError("Main changed during download. Waiting for the next build.")
        subprocess.run([*adb, "install", "-r", signed], check=True, timeout=120)
        if installed_version(adb) != version:
            raise RuntimeError("Phone version did not match after installation.")
        print(f"Installed 0.1.{version - 1} ({sha[:8]}).", flush=True)


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        print('Stopped.')
