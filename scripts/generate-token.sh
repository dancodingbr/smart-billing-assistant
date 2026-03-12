#!/usr/bin/env bash
# Generates a signed JWT for local testing.
# Reads JWT_SECRET from .env and prints a ready-to-use Bearer token.
#
# Usage:
#   ./scripts/generate-token.sh                                    # default demo customer
#   ./scripts/generate-token.sh 00000000-0000-0000-0000-000000000001  # explicit customer UUID

set -euo pipefail

CUSTOMER_ID="${1:-00000000-0000-0000-0000-000000000001}"
ENV_FILE="$(dirname "$0")/../.env"

if [[ ! -f "$ENV_FILE" ]]; then
  echo "Error: .env file not found. Copy .env.example to .env and fill in the values." >&2
  exit 1
fi

JWT_SECRET=$(grep -E '^JWT_SECRET=' "$ENV_FILE" | cut -d '=' -f2-)

if [[ -z "$JWT_SECRET" ]]; then
  echo "Error: JWT_SECRET not set in .env" >&2
  exit 1
fi

python3 - <<EOF
from jose import jwt
token = jwt.encode({"customer_id": "$CUSTOMER_ID"}, "$JWT_SECRET", algorithm="HS256")
print(token)
EOF
