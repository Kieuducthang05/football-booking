#!/bin/sh
set -eu
publisher=$(dirname "$0")/publish_backup.sh
scratch=$(mktemp -d)
trap 'rm -rf "$scratch"' EXIT
archive="$scratch/stored_files_test.tar.gz"

# A producer that writes before failing must not publish a partial archive.
if sh "$publisher" "$archive" sh -c 'printf incomplete; exit 1'; then exit 1; fi
test ! -e "$archive"
test -z "$(ls -A "$scratch")"

# Two writers using the same name must publish exactly one complete payload.
sh "$publisher" "$archive" printf first &
first=$!
sh "$publisher" "$archive" printf second &
second=$!
successes=0
if wait "$first"; then successes=$((successes + 1)); fi
if wait "$second"; then successes=$((successes + 1)); fi
test "$successes" -eq 1
case "$(cat "$archive")" in first|second) ;; *) exit 1 ;; esac
test "$(ls -A "$scratch")" = stored_files_test.tar.gz


# Existing files must retain their bytes after a conflicting publication.
before=$(cat "$archive")
if sh "$publisher" "$archive" printf replacement; then exit 1; fi
test "$(cat "$archive")" = "$before"

# A directory collision must fail without leaving an archive inside it.
directory="$scratch/stored_files_directory.tar.gz"
mkdir "$directory"
if sh "$publisher" "$directory" printf misplaced; then exit 1; fi
test -z "$(ls -A "$directory")"
test "$(find "$scratch" -name '*.partial.*' | wc -l)" -eq 0
