#!/usr/bin/env python3
"""Checks that the Play Store documents match the app.

python3 tests/play_store_docs_test.py            everyday check
python3 tests/play_store_docs_test.py --release  also fails on unfilled [[VALUES]]
"""
import re
import struct
import sys
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DOCS = ROOT / "docs/play-store"
MAIN = ROOT / "app/src/main"
A = "{http://schemas.android.com/apk/res/android}"
RELEASE = "--release" in sys.argv

manifest = ET.parse(MAIN / "AndroidManifest.xml").getroot()
app = manifest.find("application")
gradle = (ROOT / "app/build.gradle").read_text("utf-8")
listing = (DOCS / "store-listing.md").read_text("utf-8")
answers = (DOCS / "play-console-answers.md").read_text("utf-8")
policy = (DOCS / "pages/privacy-policy.html").read_text("utf-8")
agreement = (DOCS / "pages/user-agreement.html").read_text("utf-8")
java = "\n".join(p.read_text("utf-8") for p in sorted((MAIN / "java").rglob("*.java")))
native = "\n".join(p.read_text("utf-8") for p in sorted((MAIN / "cpp").glob("*.*")))


def permissions():
    return {e.get(A + "name").rsplit(".", 1)[-1]
            for tag in ("uses-permission", "uses-permission-sdk-23") for e in manifest.findall(tag)}


def section(text, heading):
    return re.search(rf"^## {re.escape(heading)}\n(.*?)(?=^## |\Z)", text, re.M | re.S).group(1)


def block(heading):
    return re.search(r"```\n(.*?)\n```", section(listing, heading), re.S).group(1)


def fact(name):
    return re.search(rf"^\| {re.escape(name)} \| (.+?) \|$", answers, re.M).group(1)


class AppMatchesDocuments(unittest.TestCase):
    def assertNoMatch(self, text, pattern):
        self.assertEqual(re.findall(pattern, text), [])  # short message, not the whole source

    def test_permissions_are_exactly_the_documented_ones(self):
        documented = set(re.findall(r"^\| ([A-Z_]+) \|", section(answers, "Permissions"), re.M))
        self.assertEqual(permissions(), documented)

    def test_app_is_offline_as_the_documents_say(self):
        self.assertIn("does not ask Android for internet access", policy)
        self.assertNotIn("INTERNET", permissions())

    def test_no_ads_or_tracking_libraries(self):
        self.assertIn("contains no ads", policy)
        self.assertNotRegex(gradle, r"(?i)play-services|firebase|admob|analytics|crashlytics|facebook|applovin|unity")

    def test_service_types(self):
        types = {e.get(A + "foregroundServiceType") for e in app.findall("service")} - {None}
        self.assertEqual(types, {"microphone"})
        self.assertIn("**Type:** microphone", answers)

    def test_nothing_is_recorded_to_a_file(self):
        self.assertIn("never saves the sound to a file", policy)
        self.assertNoMatch(java, r"MediaRecorder|MediaMuxer|FileOutputStream|FileWriter|RandomAccessFile|openFileOutput")
        self.assertNoMatch(native, r"\bfopen\s*\(|\bofstream\b|\bfwrite\s*\(")

    def test_settings_stay_out_of_backups(self):
        self.assertIn("not included in Android backups", policy)
        self.assertEqual(app.get(A + "allowBackup"), "false")

    def test_name_package_and_android_versions(self):
        name = app.get(A + "label")
        for text in (block("App name"), policy, agreement):
            self.assertIn(name, text)
        self.assertEqual(fact("Package name"), re.search(r"applicationId '(.+?)'", gradle).group(1))
        target = re.search(r"targetSdk (\d+)", gradle).group(1)
        self.assertEqual(fact("Target Android"), f"API {target}")
        self.assertEqual(fact("Minimum Android"), f"API {re.search(r'minSdk (.+)', gradle).group(1)}")
        self.assertGreaterEqual(int(target), 36, "Google Play requires API 36")

    def test_policy_and_agreement_open_inside_the_app(self):
        for page in ("privacy-policy.html", "user-agreement.html"):
            self.assertTrue(page in java, f"{page}: Google Play requires the privacy policy inside the app too")


class ListingFollowsPlayRules(unittest.TestCase):
    def test_text_lengths(self):
        for heading, limit in (("App name", 30), ("Short description", 80), ("Full description", 4000)):
            with self.subTest(heading):
                self.assertTrue(0 < len(block(heading)) <= limit, len(block(heading)))

    def test_youtube_is_not_used_as_branding(self):
        for text in (block("App name"), block("Short description"), app.get(A + "label")):
            self.assertNotRegex(text, r"(?i)you-?tube|\bYT\b")
        for text in (block("Full description"), agreement):
            self.assertRegex(text, r"not made, endorsed or sponsored by YouTube")

    def test_policy_has_what_google_asks_for(self):
        self.assertIn("<h1>Privacy policy</h1>", policy)
        for heading in ("Microphone", "Sharing, storage and deletion", "Contact"):
            self.assertIn(f"<h2>{heading}</h2>", policy)

    def test_graphic_sizes(self):
        for name, size in (("icon-512.png", (512, 512)), ("feature-graphic.png", (1024, 500))):
            with self.subTest(name):
                data = (DOCS / "graphics" / name).read_bytes()
                self.assertEqual(data[:8], b"\x89PNG\r\n\x1a\n")
                self.assertEqual(struct.unpack(">II", data[16:24]), size)
                self.assertLessEqual(len(data), 1024 * 1024)
                if name.startswith("feature"):
                    self.assertEqual(data[25], 2, "must be 24-bit PNG without transparency")


@unittest.skipUnless(RELEASE, "only checked with --release")
class ReadyToPublish(unittest.TestCase):
    def test_no_values_left_to_fill(self):
        left = {v for t in (listing, answers, policy, agreement) for v in re.findall(r"\[\[[A-Z_]+\]\]", t)}
        self.assertEqual(left, set())


if __name__ == "__main__":
    unittest.main(argv=[a for a in sys.argv if a != "--release"])
