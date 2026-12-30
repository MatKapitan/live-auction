#!/bin/bash
# Brings one version to the server and waits until it really runs: release.sh <version>
# Needs AWS_REGION, BUCKET, INSTANCE_ID and SITE (the domain). The images must already be in the registry.
set -euo pipefail
export MSYS_NO_PATHCONV=1 AWS_PAGER=""
version=$1
folder=/opt/live-auction/releases/$version

aws s3 cp --recursive --only-show-errors "$(dirname "$0")/../server" "s3://$BUCKET/releases/$version"

# A brand-new server may still be installing Docker, so the first line waits for that.
script="timeout 600 bash -c 'until [ -e /opt/live-auction/ready ]; do sleep 2; done' \
&& aws s3 cp --recursive --only-show-errors --region $AWS_REGION s3://$BUCKET/releases/$version $folder \
&& bash $folder/deploy.sh $version"
command=$(aws ssm send-command --instance-ids "$INSTANCE_ID" --document-name AWS-RunShellScript \
  --comment "Deploy $version" --parameters "{\"commands\": [\"$script\"], \"executionTimeout\": [\"1200\"]}" \
  --query Command.CommandId --output text)

ask() {
  aws ssm get-command-invocation --command-id "$command" --instance-id "$INSTANCE_ID" --query "$1" --output text
}
status=Pending
while [[ $status =~ ^(Pending|InProgress|Delayed)$ ]]; do
  sleep 3
  status=$(ask Status 2>/dev/null || echo Pending) # the command is not visible in the first moment
done
ask '[StandardOutputContent, StandardErrorContent]'
if [ "$status" != Success ]; then
  echo "The deployment failed: $status" >&2
  exit 1
fi

# The server says it is fine. Now look at it from outside, as a visitor would.
for _ in {1..20}; do
  if [ "$(curl -fsS --max-time 5 "https://$SITE/version" 2>/dev/null)" = "$version" ]; then
    echo "https://$SITE runs version $version"
    exit 0
  fi
  sleep 3
done
echo "https://$SITE does not show version $version" >&2
exit 1
