import io
from pathlib import Path
import tarfile
import tempfile
import unittest
from unittest.mock import patch

from restore_stored_files import restore


OLD = "11111111-1111-4111-8111-111111111111.jpg"
NEW = "22222222-2222-4222-8222-222222222222.png"


class RestoreTests(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.data = self.root / "data"
        self.data.mkdir()
        (self.data / OLD).write_bytes(b"original")
        self.archive = self.root / "stored_files_test.tar.gz"

    def bundle(self, entries):
        with tarfile.open(self.archive, "w:gz") as archive:
            for name, content, kind in entries:
                member = tarfile.TarInfo(name)
                member.type = kind
                if kind in (tarfile.SYMTYPE, tarfile.LNKTYPE):
                    member.linkname = "../../outside"
                if kind == tarfile.REGTYPE:
                    member.size = len(content)
                    archive.addfile(member, io.BytesIO(content))
                else:
                    archive.addfile(member)

    def assert_original_untouched(self):
        self.assertEqual((self.data / OLD).read_bytes(), b"original")
        self.assertEqual([path.name for path in self.data.iterdir()], [OLD])

    def test_success_retains_previous_data_and_blocks_another_restore(self):
        self.bundle([(".", b"", tarfile.DIRTYPE), ("./" + NEW, b"new", tarfile.REGTYPE)])
        previous = restore(self.archive, self.data)
        self.assertEqual((self.data / NEW).read_bytes(), b"new")
        self.assertEqual((previous / OLD).read_bytes(), b"original")
        self.assertFalse((self.data / OLD).exists())
        with self.assertRaises(ValueError):
            restore(self.archive, self.data)

    def test_corrupt_gzip_is_rejected_before_mutation(self):
        self.bundle([(NEW, b"new", tarfile.REGTYPE)])
        blob = bytearray(self.archive.read_bytes())
        blob[-8] ^= 1
        self.archive.write_bytes(blob)
        with self.assertRaises(OSError):
            restore(self.archive, self.data)
        self.assert_original_untouched()

    def test_traversal_absolute_paths_and_links_are_rejected(self):
        for name, kind in [("../outside", tarfile.REGTYPE), ("/outside", tarfile.REGTYPE),
                           (NEW, tarfile.SYMTYPE), (NEW, tarfile.LNKTYPE), (NEW, tarfile.FIFOTYPE)]:
            with self.subTest(name=name, kind=kind):
                self.bundle([(name, b"bad", kind)])
                with self.assertRaises(ValueError):
                    restore(self.archive, self.data)
                self.assert_original_untouched()
                self.assertFalse((self.root / "outside").exists())

    def test_duplicate_names_are_rejected(self):
        self.bundle([(NEW, b"one", tarfile.REGTYPE), ("./" + NEW, b"two", tarfile.REGTYPE)])
        with self.assertRaises(ValueError):
            restore(self.archive, self.data)
        self.assert_original_untouched()

    def test_disk_full_while_staging_leaves_existing_files_untouched(self):
        self.bundle([(NEW, b"new", tarfile.REGTYPE)])
        with patch("restore_stored_files.shutil.copyfileobj", side_effect=OSError("disk full")):
            with self.assertRaises(OSError):
                restore(self.archive, self.data)
        self.assert_original_untouched()

    def test_failed_promotion_restores_old_files(self):
        self.bundle([(OLD, b"replacement", tarfile.REGTYPE), (NEW, b"new", tarfile.REGTYPE)])
        real_rename = Path.rename

        def failing_rename(source, target):
            if source.parent.name == "staged" and source.name == NEW:
                raise OSError("promotion failure")
            return real_rename(source, target)

        with patch.object(Path, "rename", failing_rename):
            with self.assertRaises(OSError):
                restore(self.archive, self.data)
        self.assert_original_untouched()

    def test_failed_rollback_retains_recovery_workspace(self):
        self.bundle([(NEW, b"new", tarfile.REGTYPE)])
        real_rename = Path.rename

        def failing_rename(source, target):
            if source.parent.name in ("staged", "previous"):
                raise OSError("unavailable storage")
            return real_rename(source, target)

        with patch.object(Path, "rename", failing_rename):
            with self.assertRaises(RuntimeError):
                restore(self.archive, self.data)
        workspace = next(self.data.glob(".restore-*"))
        self.assertEqual((workspace / "previous" / OLD).read_bytes(), b"original")


if __name__ == "__main__":
    unittest.main()
