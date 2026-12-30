# Deployment

| Folder | What is in it | Where it runs |
|---|---|---|
| [`aws/`](aws) | `stack.yaml` describes everything on AWS. `create.sh` creates it, `release.sh` brings one version to the server | Your computer and GitHub Actions |
| [`server/`](server) | The Compose file and the scripts to deploy, back up and restore | The server |
| [`localstack/`](localstack) | A rehearsal of all of this without AWS | Your computer |

## Rehearsal without AWS

You need Docker, the AWS CLI, Python, `lstk` with a LocalStack account (the free plan is enough), and free ports 80, 443, 4566 and 5001. On Windows, use Git Bash.

```bash
lstk start --config deploy/localstack/lstk.toml
bash deploy/localstack/test.sh
```

The test creates the AWS resources, installs an empty Amazon Linux server, deploys, updates, tries a broken version, makes a backup, restores it and reboots the server. It uses the same files as the real deployment, and it cannot reach the real AWS: it ignores your AWS profiles and sends every call to this computer.

**Real in this test:** the CloudFormation template, S3, Parameter Store, the setup script, Docker on Amazon Linux, and every script in `aws/` and `server/`.

**Not real, so only AWS can prove it:**

- The server is a container. LocalStack's free plan creates EC2 servers only on paper.
- Run Command is replaced by [`bin/aws`](localstack/bin/aws), because the free plan answers "Success" without running anything.
- Permissions are not checked, so a missing right in a role is not found.
- The login from GitHub to AWS, the budget alerts, the real certificate and the ARM processor are not covered.

Clean up:

```bash
docker compose -f deploy/localstack/compose.yaml down -v
lstk stop --config deploy/localstack/lstk.toml
```
