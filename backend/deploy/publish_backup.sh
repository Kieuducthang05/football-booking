#!/bin/sh
# Publish a completed archive without replacing an existing one.
set -eu
umask 077
destination=$1
shift
partial=$(mktemp "${destination}.partial.XXXXXX")
trap 'rm -f "$partial"' EXIT
trap 'exit 1' HUP INT TERM
"$@" > "$partial"
ln "$partial" "$destination"
