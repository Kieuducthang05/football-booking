"""Offline restore for the flat UUID storage layout, with retained rollback files."""

import gzip
import os
from pathlib import Path
import re
import shutil
import tarfile


STORAGE_NAME = re.compile(
    r"[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
    r"(?:\.(?:pdf|txt|jpg|jpeg|png|webp))?"
)
ARCHIVE_NAME = re.compile(r"stored_files_[A-Za-z0-9_-]+\.tar\.gz")


def restore(archive: Path, data: Path) -> Path:
    archive = Path(archive)
    data = Path(data)
    if not ARCHIVE_NAME.fullmatch(archive.name) or archive.is_symlink() or not archive.is_file():
        raise ValueError("A regular stored_files_*.tar.gz archive is required")
    if data.is_symlink() or not data.is_dir():
        raise ValueError("Storage must be an existing directory")
    # mkdir is the exclusive claim on this volume, including across containers.
    workspace = data / ".restore-active"
    try:
        workspace.mkdir(mode=0o700)
    except FileExistsError as error:
        raise ValueError("Restore workspace exists; inspect it before retrying") from error

    staged = workspace / "staged"
    previous = workspace / "previous"
    moved_old = []
    promoted = []
    try:
        old_files = sorted(path for path in data.iterdir() if path != workspace)
        for path in old_files:
            if path.name.startswith(".restore-"):
                raise ValueError("Previous restore workspace exists; recover or archive it before retrying")
            if path.is_symlink() or not path.is_file() or not STORAGE_NAME.fullmatch(path.name):
                raise ValueError("Storage contains an unexpected entry: " + path.name)

        # Read to EOF first: tar can stop before gzip verifies its trailer/checksum.
        with gzip.open(archive, "rb") as compressed:
            while compressed.read(1024 * 1024):
                pass

        staged.mkdir()
        previous.mkdir()
        with tarfile.open(archive, "r:gz") as bundle:
            names = set()
            for member in bundle:
                if member.isdir() and member.name in (".", "./"):
                    continue
                name = member.name[2:] if member.name.startswith("./") else member.name
                if (not member.isfile() or not STORAGE_NAME.fullmatch(name)
                        or name in names or member.size < 0):
                    raise ValueError("Unsafe or duplicate archive entry: " + member.name)
                names.add(name)
                # Never use extractall: reject links, paths and special files explicitly.
                with bundle.extractfile(member) as source, (staged / name).open("xb") as target:
                    shutil.copyfileobj(source, target, 1024 * 1024)
                    target.flush()
                    os.fsync(target.fileno())
                if (staged / name).stat().st_size != member.size:
                    raise ValueError("Incomplete archive entry: " + name)
                if os.name == "posix":
                    # Match the storage directory's application user, never archive uid/gid.
                    owner = data.stat()
                    os.chown(staged / name, owner.st_uid, owner.st_gid)
                    (staged / name).chmod(0o600)

        # The backend must be stopped. Renames stay on the same mounted filesystem.
        for path in old_files:
            path.rename(previous / path.name)
            moved_old.append(path.name)
        for path in sorted(staged.iterdir()):
            path.rename(data / path.name)
            promoted.append(path.name)
    except BaseException:
        try:
            for name in reversed(promoted):
                (data / name).rename(staged / name)
            for name in reversed(moved_old):
                (previous / name).rename(data / name)
        except BaseException as rollback_error:
            raise RuntimeError("Restore interrupted; preserve and recover " + str(workspace)) from rollback_error
        shutil.rmtree(workspace)
        raise

    # Keep previous data even after success for manual rollback; never auto-delete it.
    print("Restore complete. Previous files retained at " + str(previous))
    return previous


if __name__ == "__main__":
    name = os.environ.get("RESTORE_ARCHIVE", "")
    if not ARCHIVE_NAME.fullmatch(name):
        raise SystemExit("RESTORE_ARCHIVE must be a stored_files_*.tar.gz basename")
    restore(Path("/backups") / name, Path("/data"))
