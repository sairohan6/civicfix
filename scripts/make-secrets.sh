#!/bin/sh
# Creates each secret once. A later start keeps them, or the database would refuse its own password.
set -eu
umask 022
for name in POSTGRES_PASSWORD JWT_SECRET; do
  [ -s "/secrets/$name" ] || head -c 32 /dev/urandom | od -An -tx1 | tr -d ' \n' > "/secrets/$name"
done
# Short enough to type.
[ -s /secrets/DEMO_PASSWORD ] || head -c 6 /dev/urandom | od -An -tx1 | tr -d ' \n' > /secrets/DEMO_PASSWORD
