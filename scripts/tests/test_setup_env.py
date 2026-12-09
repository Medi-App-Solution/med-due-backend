import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / "scripts" / "setup-env.sh"
EXAMPLE = ROOT / ".env.example"


class SetupEnvTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.env_file = Path(self.temp.name) / ".env"
        self.env = {**os.environ, "ENV_FILE": str(self.env_file), "EXAMPLE_FILE": str(EXAMPLE)}

    def run_script(self, command):
        return subprocess.run([str(SCRIPT), command], env=self.env, capture_output=True, text=True)

    @unittest.skipUnless(shutil.which("openssl"), "openssl is required")
    def test_init_creates_private_file_without_placeholders(self):
        result = self.run_script("init")
        self.assertEqual(0, result.returncode, result.stderr)
        self.assertEqual(0o600, self.env_file.stat().st_mode & 0o777)
        self.assertNotIn("change-me", self.env_file.read_text())

    def test_check_rejects_placeholders(self):
        self.env_file.write_text(EXAMPLE.read_text())
        result = self.run_script("check")
        self.assertNotEqual(0, result.returncode)
        self.assertIn("placeholder values", result.stderr)

    def test_check_accepts_complete_values(self):
        self.env_file.write_text(
            "DB_HOST=localhost\nDB_PORT=5432\nDB_NAME=med_due\nDB_USER=med_due_app\n"
            "DB_PASSWORD=app-secret\nSPRING_FLYWAY_USER=med_due_owner\n"
            "SPRING_FLYWAY_PASSWORD=owner-secret\nJWT_SECRET=jwt-secret-at-least-32-bytes-long\n"
        )
        result = self.run_script("check")
        self.assertEqual(0, result.returncode, result.stderr)


if __name__ == "__main__":
    unittest.main()
