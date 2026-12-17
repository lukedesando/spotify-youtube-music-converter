import json
import unittest
from unittest.mock import patch

import update_phone as phone


class PhoneTests(unittest.TestCase):
    def test_watch_requires_serial(self):
        with patch("sys.argv", ["update_phone.py", "--watch"]), self.assertRaises(SystemExit):
            phone.main()

    def test_run_selection(self):
        run = dict(headBranch="main", headSha="abc", event="push",
                   number=12, databaseId=55, conclusion="success")
        for change in (dict(headSha="old"), dict(event="pull_request"),
                       dict(conclusion="failure"), dict(headBranch="other")):
            with patch.object(phone, "gh", return_value=json.dumps([run | change])):
                self.assertIsNone(phone.current_run("abc"))
        with patch.object(phone, "gh", return_value=json.dumps([run])):
            self.assertEqual(phone.current_run("abc"), ("55", 13))

    def test_wrong_package_or_version(self):
        for package, version in [("another.app", 13), (phone.PACKAGE, 14)]:
            info = f"package: name='{package}' versionCode='{version}'"
            with patch("subprocess.check_output", return_value=info), self.assertRaises(RuntimeError):
                phone.validate_apk("aapt", "test.apk", 13)

    def test_no_repeat_or_downgrade(self):
        for installed in (13, 14):
            with patch.object(phone, "main_sha", return_value="abc"), \
                    patch.object(phone, "current_run", return_value=("55", 13)), \
                    patch.object(phone, "installed_version", return_value=installed), \
                    patch.object(phone, "gh") as download:
                phone.update([], [], "aapt", "key")
                download.assert_not_called()

    def test_update_and_stale_download(self):
        adb = ["adb", "-s", "phone1"]
        info = f"package: name='{phone.PACKAGE}' versionCode='13'"
        for head in ("abc", "new"):
            with patch.object(phone, "main_sha", side_effect=["abc", head]), \
                    patch.object(phone, "current_run", return_value=("55", 13)), \
                    patch.object(phone, "gh"), patch("subprocess.run") as run, \
                    patch("subprocess.check_output", side_effect=["versionCode=1", info, "versionCode=13"]):
                if head == "abc":
                    phone.update(adb, ["signer"], "aapt", "key")
                    self.assertEqual(run.call_args.args[0][:-1], adb + ["install", "-r"])
                else:
                    with self.assertRaises(RuntimeError):
                        phone.update(adb, ["signer"], "aapt", "key")
                    self.assertEqual(run.call_count, 2)
