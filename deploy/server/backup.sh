#!/bin/bash
# Copies the database to S3. A timer starts this every night, before the demo data is deleted.
source "$(dirname "$0")/common.sh"
file=$(mktemp)
trap 'rm -f "$file"' EXIT

# First into a file: if pg_dump stops halfway, no broken backup reaches S3.
compose_for "$(current_version)" exec -T postgres pg_dump -U live_auction --format=custom live_auction > "$file"
key="backups/$(date -u +%Y-%m-%dT%H%M%S).dump"
aws s3 cp --only-show-errors "$file" "s3://$BUCKET/$key"
echo "Saved $key"
