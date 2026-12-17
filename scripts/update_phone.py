"""Re-sign the current green main APK locally and update one authorized device."""
import argparse
import json
import os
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
        "--json", "databaseId,headSha,headBranch,event,conclusion",
    ))
    for run in runs:
        if (run["headSha"] == sha and run["headBranch"] == "main"
                and run["event"] in ("push", "workflow_dispatch")
                and run["conclusion"] == "success"):
            return str(run["databaseId"])
    raise SystemExit("No successful CI build for current main. Check GitHub Actions.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--serial", help="ADB serial if more than one device is connected")
    args = parser.parse_args()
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
    subprocess.run([*adb, "get-state"], check=True)
    sha = main_sha()
    run = current_run(sha)
    print(f"Updating from {REPO} main {sha}, run {run}")
    with tempfile.TemporaryDirectory() as folder:
        gh("run", "download", run, "--repo", REPO, "--name", "converter-debug",
           "--dir", folder)
        apk = Path(folder) / "app-debug.apk"
        signed = Path(folder) / "update.apk"
        if main_sha() != sha:
            raise SystemExit("Main changed while downloading. Run again after CI passes.")
        subprocess.run([*signer, "sign", "--ks", key, "--ks-key-alias", "androiddebugkey",
                        "--ks-pass", "pass:android", "--key-pass", "pass:android",
                        "--out", signed, apk], check=True)
        subprocess.run([*signer, "verify", "--print-certs", signed], check=True)
        subprocess.run([*adb, "install", "-r", signed], check=True)


if __name__ == "__main__":
    main()
