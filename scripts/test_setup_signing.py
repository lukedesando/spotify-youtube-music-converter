import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import setup_signing as signing


class SigningTests(unittest.TestCase):
    def test_existing_secret_stops_setup(self):
        with patch.object(signing, "secret_exists", return_value=True), patch("subprocess.run") as run:
            signing.setup()
            run.assert_not_called()

    def test_no_new_key_after_release(self):
        with tempfile.TemporaryDirectory() as home, patch.object(Path, "home", return_value=Path(home)), \
                patch.object(signing, "secret_exists", return_value=False), \
                patch("subprocess.check_output", return_value="android-0.1.5"):
            with self.assertRaisesRegex(SystemExit, "Restore"):
                signing.setup()

    @unittest.skipUnless(os.name == "nt", "Requires Windows DPAPI")
    def test_windows_recovery_after_interrupted_upload(self):
        real_run = subprocess.run
        uploads = []

        def run(args, **kwargs):
            if args[0] != "gh":
                return real_run(args, **kwargs)
            self.assertEqual(args[1:4], ["secret", "set", signing.SECRET])
            uploads.append(kwargs["input"])
            if len(uploads) == 1:
                raise subprocess.CalledProcessError(1, args)

        original = subprocess.check_output

        def output(args, **kwargs):
            if args[0] == "gh":
                return ""
            return original(args, **kwargs)

        with tempfile.TemporaryDirectory() as home, patch.object(Path, "home", return_value=Path(home)), \
                patch.object(signing, "secret_exists", side_effect=[False, False, False, False, True]), \
                patch("subprocess.check_output", side_effect=output), patch("subprocess.run", side_effect=run):
            with self.assertRaises(subprocess.CalledProcessError):
                signing.setup()
            signing.setup()
            self.assertTrue(len(uploads) == 2 and uploads[0] == uploads[1])
            folder = Path(home) / ".android" / "converter-release"
            self.assertEqual([p.name for p in folder.iterdir()], ["converter.dpapi"])
            self.assertTrue(uploads[0].split(b":")[0] not in (folder / "converter.dpapi").read_bytes())
