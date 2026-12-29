import contextlib
import io
import pathlib
import subprocess
import tempfile
import unittest
from unittest import mock

import sys
sys.path.insert(0, str(pathlib.Path(__file__).parent))
import apk_signer  # noqa: E402

ROOT = pathlib.Path(__file__).parent.parent
OLD = "1f" * 32
NEW = "79" * 32
OTHER = "67" * 32


def output(*lines, v2="true", v3="true"):
    """What apksigner prints, cut to the lines that matter."""
    return "\n".join([
        "Verifies",
        "Verified using v1 scheme (JAR signing): false",
        f"Verified using v2 scheme (APK Signature Scheme v2): {v2}",
        f"Verified using v3 scheme (APK Signature Scheme v3): {v3}",
        "Verified using v3.1 scheme (APK Signature Scheme v3.1): true",
        "Number of signers: 1",
        *lines,
    ]) + "\n"


def signer(name, digest):
    return f"{name} certificate SHA-256 digest: {digest}\n{name} public key SHA-256 digest: {'ab' * 32}"


ROTATED = output(
    signer("Signer (minSdkVersion=33, maxSdkVersion=2147483647)", NEW),
    signer("Signer (minSdkVersion=24, maxSdkVersion=32)", OLD),
)


class Published(unittest.TestCase):
    def test_reads_the_real_security_policy(self):
        self.assertEqual(1, len(apk_signer.published((ROOT / "SECURITY.md").read_text(encoding="utf-8"))))

    def test_reads_two_certificates_after_a_rotation(self):
        colons = ":".join(["1F"] * 32)
        self.assertEqual({OLD, NEW}, apk_signer.published(f"text\nSHA-256: {colons}\r\nSHA-256: {NEW}\n"))

    def test_no_or_broken_fingerprint_is_an_error(self):
        for text in ("", "1. SHA-256 of the file", "SHA-256: B6:B2", f"SHA-256: {OLD}\nSHA-256: oops"):
            with self.subTest(text), self.assertRaises(ValueError):
                apk_signer.published(text)


class Problems(unittest.TestCase):
    def test_accepts_the_published_certificate_however_apksigner_names_it(self):
        for name in ("Signer #1", "V3.0 Signer:", "Signer (minSdkVersion=24, maxSdkVersion=32)"):
            with self.subTest(name):
                self.assertEqual([], apk_signer.problems(output(signer(name, OLD)), {OLD}))

    def test_refuses_another_certificate(self):
        self.assertIn(OTHER, apk_signer.problems(output(signer("V3.0 Signer:", OTHER)), {OLD})[0])

    def test_after_a_rotation_one_of_the_two_keys_is_not_enough(self):
        for digest in (OLD, NEW):
            with self.subTest(digest):
                self.assertEqual(1, len(apk_signer.problems(output(signer("Signer #1", digest)), {OLD, NEW})))

    def test_a_rotated_apk_needs_both_certificates_published(self):
        self.assertEqual([], apk_signer.problems(ROTATED, {OLD, NEW}))
        self.assertEqual(1, len(apk_signer.problems(ROTATED, {OLD})))
        self.assertEqual(1, len(apk_signer.problems(ROTATED, {NEW})))

    def test_refuses_an_apk_with_no_named_signer(self):
        self.assertEqual(1, len(apk_signer.problems(output(), {OLD})))

    def test_needs_v2_and_v3(self):
        self.assertEqual(["not signed with v2"], apk_signer.problems(output(signer("Signer #1", OLD), v2="false"), {OLD}))
        # v3.1 alone does not count as v3
        self.assertEqual(["not signed with v3"], apk_signer.problems(output(signer("Signer #1", OLD), v3="false"), {OLD}))


class Main(unittest.TestCase):
    def run_main(self, results, security=f"SHA-256: {OLD}\n"):
        with tempfile.TemporaryDirectory() as folder:
            policy = pathlib.Path(folder) / "SECURITY.md"
            policy.write_text(security, encoding="utf-8")
            done = [subprocess.CompletedProcess([], code, out, "") for code, out in results]
            with mock.patch.dict("os.environ", {"APKSIGNER": "apksigner"}), \
                    mock.patch.object(apk_signer.subprocess, "run", side_effect=done), \
                    contextlib.redirect_stdout(io.StringIO()):
                return apk_signer.main([str(policy), *(f"{n}.apk" for n in range(len(results)))])

    def test_one_bad_apk_fails_the_job(self):
        good = (0, output(signer("Signer #1", OLD)))
        self.assertEqual(0, self.run_main([good, good]))
        self.assertEqual(1, self.run_main([(0, output(signer("Signer #1", OTHER))), good]))
        self.assertEqual(1, self.run_main([(1, "DOES NOT VERIFY"), good]))

    def test_no_pin_fails_the_job(self):
        self.assertEqual(1, self.run_main([(0, output(signer("Signer #1", OLD)))], security="nothing"))

    def test_no_apk_fails_the_job(self):
        self.assertEqual(2, self.run_main([]))


if __name__ == "__main__":
    unittest.main()
