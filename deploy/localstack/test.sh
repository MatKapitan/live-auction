#!/bin/bash
# Plays the whole life of the server on this computer, with the same files that are used on AWS:
# create, deploy, update, a broken version, backup, restore, reboot.
#
#   lstk start --config deploy/localstack/lstk.toml
#   bash deploy/localstack/test.sh
#
# At the end the site is still running on https://localhost.
set -euo pipefail
export MSYS_NO_PATHCONV=1
cd "$(dirname "$0")/../.."

# Never the real AWS: no profiles, no real keys, and every call goes to this computer.
export AWS_CONFIG_FILE=/dev/null AWS_SHARED_CREDENTIALS_FILE=/dev/null AWS_PAGER=""
export AWS_ENDPOINT_URL=http://localhost:4566 AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=eu-north-1
unset AWS_PROFILE AWS_SESSION_TOKEN

compose=(docker compose -f deploy/localstack/compose.yaml)
RUN=$(mktemp -d)
if type -P cygpath >/dev/null; then RUN=$(cygpath -m "$RUN"); fi # Windows programs cannot read /tmp/...
trap 'rm -rf "$RUN"' EXIT
REAL_AWS=$(type -P aws)
SERVER=live-auction-localstack-server-1
export RUN REAL_AWS SERVER
export PATH="$PWD/deploy/localstack/bin:$PATH"
export CURL_HOME=$RUN # Caddy signs the certificate for "localhost" itself, so curl must not check it
echo insecure >"$RUN/.curlrc"

step() { printf '\n== %s\n' "$1"; }
ok() { echo "   ok: $1"; }
fail() { echo "   FAILED: $1" >&2; exit 1; }
equal() { if [ "$2" = "$3" ]; then ok "$1: $2"; else fail "$1: expected $3, got $2"; fi; }
output() { aws cloudformation describe-stacks --stack-name live-auction --query "Stacks[0].Outputs[?OutputKey=='$1'].OutputValue" --output text; }
version() { curl -fsS --max-time 3 https://localhost/version 2>/dev/null || echo none; }
on_server() { docker exec "$SERVER" bash -c "$1"; }

# --- a visitor ---
json() { python -I -c "import json,sys; print(json.load(sys.stdin)$1)"; }
visit() { curl -sS --max-time 10 -b "$RUN/cookies" -c "$RUN/cookies" -H "X-XSRF-TOKEN: $(awk '$6 == "XSRF-TOKEN" {print $7}' "$RUN/cookies" 2>/dev/null)" "$@"; }
price() { visit "https://localhost/api/auctions/$1" | json "['currentPriceCents']"; }
who() { visit https://localhost/api/auth/me | json "['displayName']"; }
enter() {
  rm -f "$RUN/cookies"
  visit https://localhost/api/auth/me
  visit -X POST https://localhost/api/auth/demo >"$RUN/demo"
  visit https://localhost/api/auth/login --data-urlencode "username=$(json "['username']" <"$RUN/demo")" --data-urlencode "password=$(json "['password']" <"$RUN/demo")"
}
live() { # live <website>: the answer when JavaScript of that website opens a live connection
  curl -sS --http1.1 --max-time 2 -o "$RUN/answer" -w '%{http_code}' -H "Origin: $1" -H 'Connection: Upgrade' \
    -H 'Upgrade: websocket' -H 'Sec-WebSocket-Version: 13' -H 'Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==' \
    https://localhost/ws 2>/dev/null || true # an open connection never ends, so curl gives up after 2 seconds
}
bid() { # bid <auction> <cents>
  visit -o "$RUN/answer" -w '%{http_code}' -H 'Content-Type: application/json' "https://localhost/api/auctions/$1/bids" \
    -d "{\"amountCents\": $2, \"clientBidId\": \"$(python -I -c 'import uuid; print(uuid.uuid4())')\"}"
}

step "Start an empty server and a registry"
curl -fsS "$AWS_ENDPOINT_URL/_localstack/info" >/dev/null || fail "LocalStack is not running"
"${compose[@]}" down -v --remove-orphans >/dev/null 2>&1
aws cloudformation delete-stack --stack-name live-auction
"${compose[@]}" up -d --build --quiet-pull >/dev/null 2>&1
build_images() {
  local registry=localhost:5001/matkapitan
  docker build -q -t $registry/live-auction-app:v1 backend
  docker build -q -t $registry/live-auction-web:v1 frontend
  printf 'FROM %s/live-auction-app:v1\nENTRYPOINT ["java", "-jar", "missing.jar"]\n' $registry |
    docker build -q -t $registry/live-auction-app:broken -
  docker tag $registry/live-auction-app:v1 $registry/live-auction-app:v2
  for tag in v2 broken; do docker tag $registry/live-auction-web:v1 $registry/live-auction-web:$tag; done
  for image in app:v1 app:v2 app:broken web:v1 web:v2 web:broken; do docker push -q $registry/live-auction-$image; done
}
build_images >"$RUN/images.log" 2>&1 & # takes a while, so it runs beside the next steps
images=$!
ok "both are running"

step "Create the AWS resources"
bash deploy/aws/create.sh localhost nobody@example.test | sed 's/^/   /'
BUCKET=$(output Bucket) INSTANCE_ID=$(output InstanceId)
export BUCKET INSTANCE_ID SITE=localhost
password_version() { aws ssm get-parameter --name /live-auction/db-password --query Parameter.Version --output text; }
first=$(password_version)
bash deploy/aws/create.sh localhost nobody@example.test >"$RUN/again.log" 2>&1 & # checked after the next step
again=$!

step "Set the server up with the script from the template"
aws ec2 describe-instance-attribute --instance-id "$INSTANCE_ID" --attribute userData --query UserData.Value --output text |
  tr -d '\r' | base64 -d >"$RUN/setup"
docker exec -i "$SERVER" bash -s <"$RUN/setup" >"$RUN/setup.log" 2>&1 || { tail -20 "$RUN/setup.log"; fail "the setup script stopped"; }
on_server "echo REGISTRY=registry:5000/matkapitan >> /etc/live-auction.env" # only here: our own registry
ok "$(on_server 'docker compose version')"
ok "next backup: $(on_server "systemctl show live-auction-backup.timer --property NextElapseUSecRealtime --value")"
wait "$again" || { cat "$RUN/again.log"; fail "create.sh failed the second time"; }
equal "running create.sh again keeps the server" "$(output InstanceId)" "$INSTANCE_ID"
equal "running create.sh again keeps the password" "$(password_version)" "$first"

step "First deployment"
wait "$images" || { tail "$RUN/images.log"; fail "the images were not built"; }
bash deploy/aws/release.sh v1 | tail -1
equal "version" "$(version)" v1
enter
auction=$(visit https://localhost/api/auctions | json "[-1]['id']")
start=$(price "$auction")
equal "a visitor bids" "$(bid "$auction" "$start")" 201
me=$(who)
equal "live connection for our own page" "$(live https://localhost)" 101
equal "live connection for another website" "$(live https://other.example)" 403

step "Two visitors have separate limits"
demo_users() { # demo_users <visitor> <how many>: prints the last answer. Not through this computer, so the real address arrives.
  docker exec "live-auction-localstack-visitor-$1" bash -c '
    ask() { curl -sk -o /dev/null -w "%{http_code}\n" --connect-to localhost:443:server:443 -b /tmp/cookies -c /tmp/cookies "$@"; }
    ask https://localhost/api/auth/me >/dev/null
    for _ in $(seq '"$2"'); do
      ask -X POST -H "X-XSRF-TOKEN: $(awk "/XSRF-TOKEN/ {print \$7}" /tmp/cookies)" https://localhost/api/auth/demo
    done | tail -1'
}
equal "the first one asks for 10 demo users" "$(demo_users 1 10)" 201
equal "and for one more" "$(demo_users 1 1)" 429
equal "the second one asks for one" "$(demo_users 2 1)" 201

step "Update to v2"
bash deploy/aws/release.sh v2 | tail -1
equal "version" "$(version)" v2
equal "still logged in" "$(who)" "$me"

step "A broken version must not stay"
if bash deploy/aws/release.sh broken >"$RUN/broken.log" 2>&1; then fail "the broken version was reported as good"; fi
grep -E "Unable to access jarfile|running again|failed" "$RUN/broken.log" | sort -u | sed 's/^/   /'
equal "version" "$(version)" v2
equal "still logged in" "$(who)" "$me"

step "Backup and restore"
on_server "systemctl start live-auction-backup.service"
ok "in S3: $(aws s3api list-objects-v2 --bucket "$BUCKET" --prefix backups/ --query 'Contents[].[Key,Size]' --output text)"
enter
high=$(visit "https://localhost/api/auctions/$auction" | json "['minimumNextCents']")
equal "a bid after the backup" "$(bid "$auction" "$high")" 201
equal "price before the restore" "$(price "$auction")" "$high"
on_server "bash /opt/live-auction/current/restore.sh 2>&1" | tail -1 | sed 's/^/   /'
equal "price from the backup" "$(price "$auction")" "$start"

step "Reboot the server"
docker restart "$SERVER" >/dev/null
for _ in {1..60}; do visit -f -o "$RUN/answer" https://localhost/api/auctions 2>/dev/null && break; sleep 2; done
equal "version" "$(version)" v2
equal "price" "$(price "$auction")" "$start"

printf '\nEverything passed. The site is running on https://localhost (your browser will warn about the certificate).\n'
echo "Stop it with: docker compose -f deploy/localstack/compose.yaml down -v"
