"""Check that deployment environment files cannot be staged accidentally."""

from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[2]


class EnvironmentIgnoreTests(unittest.TestCase):
    def setUp(self):
        self.scratch = tempfile.TemporaryDirectory()
        self.addCleanup(self.scratch.cleanup)
        self.repository = Path(self.scratch.name)
        subprocess.run(["git", "init", "--quiet", str(self.repository)], check=True)
        shutil.copyfile(ROOT / ".gitignore", self.repository / ".gitignore")
        (self.repository / "backend").mkdir()
        shutil.copyfile(ROOT / "backend/.gitignore", self.repository / "backend/.gitignore")

    def ignored_paths(self, paths):
        result = subprocess.run(
            ["git", "-C", str(self.repository), "check-ignore", "--no-index", "-z", "--stdin"],
            input=b"\0".join(path.encode() for path in paths) + b"\0",
            stdout=subprocess.PIPE, stderr=subprocess.PIPE,
        )
        self.assertIn(result.returncode, (0, 1), result.stderr.decode())
        return set(result.stdout.decode().rstrip("\0").split("\0")) - {""}

    def test_real_environment_files_are_ignored_at_every_depth(self):
        paths = [
            prefix + name
            for prefix in ("", "backend/", "frontend/", "deploy/nested/")
            for name in (".env", ".env.prod", ".env.staging", ".env.production", ".env.local")
        ]
        self.assertEqual(self.ignored_paths(paths), set(paths))

    def test_environment_examples_and_source_remain_trackable(self):
        paths = [".env.example", "backend/.env.example", "backend/.env.staging.example",
                 "frontend/.env.example", "frontend/.env.production.example",
                 "backend/src/main/resources/application-prod.yaml", "frontend/src/vite-env.d.ts"]
        self.assertEqual(self.ignored_paths(paths), set())


if __name__ == "__main__":
    unittest.main()
