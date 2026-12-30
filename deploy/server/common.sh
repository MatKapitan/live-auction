# Shared by the scripts in this folder. They run on the server, as root.
set -euo pipefail
base=/opt/live-auction
set -a # everything that is set from here on is also visible to docker compose
source /etc/live-auction.env # BUCKET and AWS_REGION, written when the server was created

parameter() {
  aws ssm get-parameter --name "/live-auction/$1" --with-decryption --query Parameter.Value --output text
}
DB_PASSWORD=$(parameter db-password)
SITE_ADDRESS=$(parameter site-address)
set +a

# The version that is running now. Empty before the first deployment.
current_version() {
  if [ -e "$base/current" ]; then basename "$(readlink "$base/current")"; fi
}

# docker compose for one version: compose_for <version> up -d
compose_for() {
  IMAGE_TAG=$1 docker compose -f "$base/releases/$1/compose.prod.yaml" "${@:2}"
}
