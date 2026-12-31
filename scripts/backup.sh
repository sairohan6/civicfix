#!/bin/sh
# Saves the database and the photos in /backups/<date>. Runs in a container: see the compose files.
set -eu
[ -z "${PASSWORD_FILE:-}" ] || PGPASSWORD=$(cat "$PASSWORD_FILE")
export PGPASSWORD

name=${1:-$(date -u +%Y-%m-%d_%H-%M-%S)}
target=/backups/$name
[ ! -e "$target" ] || { echo "$target already exists." >&2; exit 1; }
unfinished=/backups/.$name.unfinished
mkdir -p "$unfinished"

# The database first. A photo file is written before its row, so every row in this copy has its file.
pg_dump --format=custom --file="$unfinished/database.dump"
tar -czf "$unfinished/photos.tar.gz" -C /uploads .
(cd "$unfinished" && sha256sum database.dump photos.tar.gz > SHA256SUMS)

# The real name appears only now, so an interrupted backup never looks like a good one.
mv "$unfinished" "$target"
echo "Saved $target ($(du -sh "$target" | cut -f1)). It holds personal data: keep it somewhere safe."
