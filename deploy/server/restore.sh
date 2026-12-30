#!/bin/bash
# Replaces the database with a backup: restore.sh [backups/<file>.dump]. Without a name it takes the newest.
source "$(dirname "$0")/common.sh"
version=$(current_version)
key=${1:-$(aws s3api list-objects-v2 --bucket "$BUCKET" --prefix backups/ --query 'sort_by(Contents, &LastModified)[-1].Key' --output text)}
file=$(mktemp)
trap 'rm -f "$file"' EXIT

# Download first: if that fails, the database was never touched.
aws s3 cp --only-show-errors "s3://$BUCKET/$key" "$file"
compose_for "$version" stop app
compose_for "$version" exec -T postgres psql -q -U live_auction -d postgres \
  -c 'DROP DATABASE live_auction WITH (FORCE)' -c 'CREATE DATABASE live_auction'
compose_for "$version" exec -T postgres pg_restore -U live_auction -d live_auction --exit-on-error < "$file"
compose_for "$version" up -d --wait
echo "Restored $key"
