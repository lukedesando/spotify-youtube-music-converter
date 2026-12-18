"""One-time signing setup. Run on your own computer with Python 3.10+, gh and JDK 17."""
import base64
import getpass
import os
from pathlib import Path
import secrets
import subprocess
import tempfile

REPO = "lukedesando/spotify-youtube-music-converter"
SECRET = "ANDROID_SIGNING_BUNDLE"


def secret_exists():
    names = subprocess.check_output(
        ["gh", "api", f"repos/{REPO}/actions/secrets", "--paginate", "--jq", ".secrets[].name"],
        text=True,
    )
    return SECRET in names.splitlines()


def windows_protect(data, *, decrypt=False):
    # Keep sensitive input off process command lines and PowerShell history.
    method = "Unprotect" if decrypt else "Protect"
    command = """
        $ErrorActionPreference = 'Stop'
        Add-Type -AssemblyName System.Security
        $bytes = [Convert]::FromBase64String([Console]::In.ReadToEnd())
        $result = [System.Security.Cryptography.ProtectedData]::METHOD(
            $bytes, $null, [System.Security.Cryptography.DataProtectionScope]::CurrentUser)
        [Console]::Out.Write([Convert]::ToBase64String($result))
    """.replace("METHOD", method)
    exe = Path(os.environ["SystemRoot"]) / "System32/WindowsPowerShell/v1.0/powershell.exe"
    output = subprocess.check_output(
        [str(exe), "-NoProfile", "-NonInteractive", "-Command", command],
        input=base64.b64encode(data),
    )
    return base64.b64decode(output.strip(), validate=True)


def key_bundle(key, password):
    env = dict(os.environ, CONVERTER_PASS=password)
    options = ["-keystore", str(key), "-storetype", "PKCS12", "-alias", "converter",
               "-storepass:env", "CONVERTER_PASS"]
    if not key.exists():
        subprocess.run(["keytool", "-genkeypair", *options, "-keyalg", "RSA",
                        "-keysize", "3072", "-validity", "15000", "-dname",
                        "CN=Spotify YouTube Music Converter", "-keypass:env", "CONVERTER_PASS"],
                       check=True, env=env)
        if os.name != "nt":
            key.chmod(0o600)
    subprocess.run(["keytool", "-list", *options], check=True, env=env)
    return password.encode("ascii") + b":" + base64.b64encode(key.read_bytes())


def windows_bundle(backup):
    with tempfile.TemporaryDirectory() as work:
        key = Path(work) / "converter.p12"
        if not backup.exists():
            bundle = key_bundle(key, secrets.token_hex(32))
            encrypted = windows_protect(bundle)
            if windows_protect(encrypted, decrypt=True) != bundle:
                raise SystemExit("Failed to verify Windows recovery encryption.")
            with backup.open("xb") as output:
                output.write(encrypted)
            key.unlink()
        saved = windows_protect(backup.read_bytes(), decrypt=True)
        password, encoded = saved.split(b":", 1)
        key.write_bytes(base64.b64decode(encoded, validate=True))
        return key_bundle(key, password.decode("ascii"))


def setup():
    if secret_exists():
        print("Signing secret already exists. Left it unchanged.")
        return

    folder = Path.home() / ".android" / "converter-release"
    folder.mkdir(mode=0o700, parents=True, exist_ok=True)
    key = folder / "converter.p12"
    backup = folder / "converter.dpapi"
    if backup.exists() and (key.exists() or os.name != "nt"):
        raise SystemExit("Windows recovery file found. Check the original account and key files.")
    if not key.exists() and not backup.exists():
        published = subprocess.check_output(
            ["gh", "api", f"repos/{REPO}/releases", "--paginate", "--jq", ".[].tag_name"],
            text=True,
        )
        if any(tag.startswith("android-") for tag in published.splitlines()):
            raise SystemExit(f"Restore the original signing backup in {folder} first.")

    if os.name == "nt" and not key.exists():
        bundle = windows_bundle(backup)
        print(f"Windows recovery verified: {backup}")
    else:
        password = getpass.getpass("Release key password (save in your password manager): ")
        if len(password) < 16 or not password.isascii() or not password.isalnum():
            raise SystemExit("Use 16 or more random ASCII letters and digits.")
        if not key.exists() and password != getpass.getpass("Repeat password: "):
            raise SystemExit("Passwords did not match.")
        bundle = key_bundle(key, password)
        print(f"Back up {key} securely. Keep its password separately.")

    if secret_exists():
        raise SystemExit("A signing secret appeared during setup. Upload stopped.")
    subprocess.run(["gh", "secret", "set", SECRET, "--repo", REPO], input=bundle, check=True)
    if not secret_exists():
        raise SystemExit("Could not confirm the secret. Check gh secret list before retrying.")
    print("Signing configured. Merge the release workflow or run CI manually on main.")


if __name__ == "__main__":
    setup()
