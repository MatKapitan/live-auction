#!/bin/bash
# Creates everything on AWS, or changes it after stack.yaml was changed:
#   create.sh <domain> <email for budget alerts>
# Add --no-execute-changeset to see the planned changes without making them.
set -euo pipefail
export MSYS_NO_PATHCONV=1 # Git Bash on Windows would turn /live-auction into C:/...
export AWS_REGION=${AWS_REGION:-eu-north-1} AWS_PAGER=""
here=$(dirname "$0")
email=$2
settings=("Domain=$1")
account=$(aws sts get-caller-identity --query Account --output text)
echo "AWS account: $account, region: $AWS_REGION"

# First the alarm, then the things that cost money: an email at $15 (75%) and at $20. It is not in
# stack.yaml, because CloudFormation has no budgets in Stockholm. LocalStack (account 0) has none at all.
if [ "$account" != 000000000000 ] &&
  ! aws budgets describe-budget --account-id "$account" --budget-name live-auction >/dev/null 2>&1; then
  alert() {
    echo "{\"Notification\": {\"NotificationType\": \"ACTUAL\", \"ComparisonOperator\": \"GREATER_THAN\", \"Threshold\": $1},
      \"Subscribers\": [{\"SubscriptionType\": \"EMAIL\", \"Address\": \"$email\"}]}"
  }
  aws budgets create-budget --account-id "$account" \
    --budget '{"BudgetName": "live-auction", "BudgetType": "COST", "TimeUnit": "MONTHLY",
      "BudgetLimit": {"Amount": "20", "Unit": "USD"}}' \
    --notifications-with-subscribers "[$(alert 75), $(alert 100)]"
fi

# CloudFormation cannot create secret parameters. The password is made here once and never shown.
if ! aws ssm get-parameter --name /live-auction/db-password >/dev/null 2>&1; then
  aws ssm put-parameter --name /live-auction/db-password --type SecureString --value "$(openssl rand -hex 24)" >/dev/null
fi

# Only for the first time. Later the server keeps its image, see ImageId in stack.yaml.
if ! aws cloudformation describe-stacks --stack-name live-auction >/dev/null 2>&1; then
  settings+=("ImageId=$(aws ssm get-parameter --query Parameter.Value --output text \
    --name /aws/service/ami-amazon-linux-latest/al2023-ami-kernel-default-arm64)")
fi

aws cloudformation deploy --stack-name live-auction --template-file "$here/stack.yaml" \
  --capabilities CAPABILITY_IAM --no-fail-on-empty-changeset --parameter-overrides "${settings[@]}" "${@:3}"
aws cloudformation describe-stacks --stack-name live-auction \
  --query 'Stacks[0].Outputs[].[OutputKey,OutputValue]' --output text
