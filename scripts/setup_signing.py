"""One-time signing setup. Run on your own computer with Python 3.10+, gh and JDK 17."""
import base64
import getpass
import os
from pathlib import Path
import subprocess

REPO = "lukedesando/spotify-youtube-music-converter"
SECRET = "ANDROID_SIGNING_BUNDLE"


def setup():
    existing = subprocess.check_output(
        ["gh", "secret", "list", "--repo", REPO, "--json", "name", "--jq", ".[].name"],
        text=True,
    )
    if SECRET in existing.splitlines():
        raise SystemExit("Signing is already configured. Refusing to replace the key.")

    folder = Path.home() / ".android" / "converter-release"
    folder.mkdir(mode=0o700, parents=True, exist_ok=True)
    key = folder / "converter.p12"
    if not key.exists():
        published = subprocess.check_output(
            ["gh", "api", f"repos/{REPO}/releases", "--paginate", "--jq", ".[].tag_name"],
            text=True,
        )
        if any(tag.startswith("android-") for tag in published.splitlines()):
            raise SystemExit(f"Restore the existing release key to {key} before continuing.")

    password = getpass.getpass("Release key password (save in your password manager): ")
    if len(password) < 16 or not password.isascii() or not password.isalnum():
        raise SystemExit("Use 16 or more random ASCII letters and digits.")
    env = dict(os.environ, CONVERTER_PASS=password)
    options = ["-keystore", str(key), "-storetype", "PKCS12", "-alias", "converter",
               "-storepass:env", "CONVERTER_PASS"]
    if not key.exists():
        if password != getpass.getpass("Repeat password: "):
            raise SystemExit("Passwords did not match.")
        subprocess.run(["keytool", "-genkeypair", *options, "-keyalg", "RSA",
                        "-keysize", "3072", "-validity", "15000", "-dname",
                        "CN=Spotify YouTube Music Converter", "-keypass:env", "CONVERTER_PASS"],
                       check=True, env=env)
        key.chmod(0o600)
    subprocess.run(["keytool", "-list", *options], check=True, env=env)
    print(f"Back up {key} securely. Keep its password separately.")
    bundle = password.encode("ascii") + b":" + base64.b64encode(key.read_bytes())
    subprocess.run(["gh", "secret", "set", SECRET, "--repo", REPO], input=bundle, check=True)
    print("Signing configured. Merge the release workflow or run CI manually on main.")


if __name__ == "__main__":
    setup()
