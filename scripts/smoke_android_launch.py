"""Exercise the installed release on a fresh CI emulator, with no resolver or Spotify account."""
import os
from pathlib import Path
import re
import subprocess
import time
from xml.etree import ElementTree

PACKAGE = "com.lukedesando.spotifyyoutubemusiclinker"
COMPONENT = PACKAGE + "/.MainActivity"
DUMP = "/data/local/tmp/converter-window.xml"


def adb(*args):
    command = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=35)
    if command.returncode:
        raise RuntimeError(command.stdout + command.stderr)
    return command.stdout


def open_screen(*args):
    adb("shell", "am", "force-stop", PACKAGE)
    result = adb("shell", "am", "start", "-W", "-n", COMPONENT, *args)
    if "Status: ok" not in result:
        raise RuntimeError(result)


def screen(*expected):
    for _ in range(4):
        adb("shell", "rm", "-f", DUMP)
        if "dumped to" in adb("shell", "uiautomator", "dump", DUMP):
            root = ElementTree.fromstring(adb("exec-out", "cat", DUMP))
            views = [node for node in root.iter("node") if node.get("package") == PACKAGE]
            if set(expected).issubset({node.get("text") for node in views}):
                return views
        time.sleep(0.5)
    raise RuntimeError(f"Missing on screen: {expected}")


def check_launch():
    launcher = ("-a", "android.intent.action.MAIN", "-c", "android.intent.category.LAUNCHER")
    open_screen(*launcher)
    views = screen("Mountain Dusk", "Spotify to YouTube Music")
    print("PASS: launcher rendered the initial gallery", flush=True)
    button = next(node for node in views if node.get("content-desc") == "Next theme")
    left, top, right, bottom = map(int, re.findall(r"\d+", button.get("bounds")))
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
    saved = "Twilight Moon at Ryōgoku Bridge"
    screen(saved)
    open_screen(*launcher)
    screen(saved)
    print("PASS: saved theme survived a cold restart", flush=True)
    open_screen("-a", "android.intent.action.SEND", "-t", "text/plain",
                "--es", "android.intent.extra.TEXT", "https://open.spotify.com/track/abc123")
    screen(saved, "Spotify track ID: abc123", "Enter your server address in Resolver settings.")
    print("PASS: share entry restored the theme and parsed the track offline", flush=True)


def check_apk(apk):
    adb("logcat", "-b", "crash", "-c")
    adb("install", str(apk))
    try:
        check_launch()
    except Exception:
        print(adb("logcat", "-b", "crash", "-d", "-t", "60"), flush=True)
        raise


def main():
    adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
    adb("shell", "wm", "dismiss-keyguard")
    baseline = Path(os.environ["RUNNER_TEMP"]) / "released.apk"
    if baseline.is_file():
        # Diagnostic comparison only. Never install two differently signed APKs over each other.
        print("Comparing the reported release on an isolated emulator", flush=True)
        try:
            check_apk(baseline)
        except Exception as error:
            print(f"Released build failed: {error}", flush=True)
        finally:
            adb("uninstall", PACKAGE)
    print("Testing the signed candidate", flush=True)
    check_apk(Path("converter.apk"))


if __name__ == "__main__":
    main()
