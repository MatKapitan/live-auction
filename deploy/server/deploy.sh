#!/bin/bash
# Starts a version on this server: deploy.sh <version>
# If it does not become healthy, the version from before comes back and the script fails.
source "$(dirname "$0")/common.sh"
new=$1
old=$(current_version)

start() {
  compose_for "$1" up -d --wait --wait-timeout 180 --remove-orphans
}

# Pull first: if that fails, the running version was never touched.
if compose_for "$new" pull --quiet && start "$new"; then
  ln -sfn "releases/$new" "$base/current"
  docker image prune --all --force >/dev/null # otherwise old images fill the disk
  echo "Version $new is running."
  exit 0
fi

echo "Version $new did not start. Its last log lines:" >&2
compose_for "$new" logs --tail 30 app >&2 || true
if [ -n "$old" ]; then
  start "$old"
  echo "Version $old is running again." >&2
fi
exit 1
