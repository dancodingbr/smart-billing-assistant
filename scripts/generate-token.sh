#!/usr/bin/env bash
# Generates a signed JWT for local testing using only Python stdlib (no third-party packages).
# Reads JWT_SECRET from .env; falls back to the JWT_SECRET environment variable.
#
# Usage:
#   ./scripts/generate-token.sh                                    # default demo customer
#   ./scripts/generate-token.sh 00000000-0000-0000-0000-000000000001  # explicit customer UUID

set -euo pipefail

CUSTOMER_ID="${1:-00000000-0000-0000-0000-000000000001}"
ENV_FILE="$(dirname "$0")/../.env"

# Prefer .env; fall back to JWT_SECRET already in the environment
JWT_SECRET="${JWT_SECRET:-}"

if [[ -f "$ENV_FILE" ]]; then
  FILE_SECRET=$(grep -E '^JWT_SECRET=' "$ENV_FILE" | cut -d '=' -f2-)
  if [[ -n "$FILE_SECRET" ]]; then
    JWT_SECRET="$FILE_SECRET"
  fi
fi

if [[ -z "$JWT_SECRET" ]]; then
  echo "Error: JWT_SECRET not set. Add it to .env or export JWT_SECRET=<secret>" >&2
  exit 1
fi

python3 - <<EOF
import base64, hmac, hashlib, json, time

def b64url(data):
    if isinstance(data, dict):
        data = json.dumps(data, separators=(',', ':')).encode()
    elif isinstance(data, str):
        data = data.encode()
    return base64.urlsafe_b64encode(data).rstrip(b'=').decode()

header  = b64url({"alg": "HS256", "typ": "JWT"})
payload = b64url({"customer_id": "$CUSTOMER_ID", "exp": int(time.time()) + 3600})
signing_input = f"{header}.{payload}".encode()
sig = hmac.new("$JWT_SECRET".encode(), signing_input, hashlib.sha256).digest()
print(f"{header}.{payload}.{b64url(sig)}")
EOF
