#!/usr/bin/env bash
# Generates INTERNAL_TOKEN and JWT_SECRET and writes them into .env.
#
# Usage:
#   ./scripts/setup-secrets.sh

set -euo pipefail

ENV_FILE="$(dirname "$0")/../.env"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Error: .env file not found. Run: cp .env.example .env" >&2
  exit 1
fi

INTERNAL_TOKEN=$(openssl rand -hex 32)
JWT_SECRET=$(openssl rand -hex 32)

sed -i.bak "s|^INTERNAL_TOKEN=.*|INTERNAL_TOKEN=$INTERNAL_TOKEN|" "$ENV_FILE"
sed -i.bak "s|^JWT_SECRET=.*|JWT_SECRET=$JWT_SECRET|" "$ENV_FILE"
rm -f "$ENV_FILE.bak"

echo "Secrets written to .env:"
echo "  INTERNAL_TOKEN=$INTERNAL_TOKEN"
echo "  JWT_SECRET=$JWT_SECRET"
