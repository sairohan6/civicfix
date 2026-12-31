#!/bin/sh
# Puts a backup back: restore.sh /backups/<name>. Stop the backend first. Nothing is deleted: the present
# database is kept under another name, and the present state is saved as a backup before anything changes.
set -eu
[ -z "${PASSWORD_FILE:-}" ] || PGPASSWORD=$(cat "$PASSWORD_FILE")
export PGPASSWORD

from=${1:?Say which backup, for example /backups/2026-12-31_10-00-00}
now=$(date -u +%Y%m%d_%H%M%S)
query() { psql -v ON_ERROR_STOP=1 -qAt -d postgres -c "$1"; }

(cd "$from" && sha256sum -c SHA256SUMS)
in_use=$(query "select count(*) from pg_stat_activity where datname = '$PGDATABASE'")
[ "$in_use" = 0 ] || { echo "The database is in use. Stop the backend first." >&2; exit 1; }

sh "$(dirname "$0")/backup.sh" "before-restore-$now"

# Into a new database. If anything in the backup is broken, this fails and the present one was not touched.
query "create database restoring_$now"
pg_restore --exit-on-error --no-owner --dbname="restoring_$now" "$from/database.dump"
psql -qAt -d "restoring_$now" -c "select count(*) || ' issues and ' || (select count(*) from image) || ' photos in the backup' from civic_issue"

# Photo names are random and never reused, so files that are already there stay as they are.
tar -xzf "$from/photos.tar.gz" -C /uploads --skip-old-files

query "alter database $PGDATABASE rename to ${PGDATABASE}_before_$now"
query "alter database restoring_$now rename to $PGDATABASE"
echo "Restored $from. The database from before is still there as ${PGDATABASE}_before_$now."
