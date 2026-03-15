"""Unit tests for scripts/generate-token.sh.

These tests reproduce the failure mode where the script is invoked from a
Python environment that does not have `python-jose` installed (e.g. system
Python outside the agent-service venv).

The tests pass JWT_SECRET via environment variable so they work in CI
without a .env file on disk.
"""

import base64
import json
import os
import subprocess
from pathlib import Path

import pytest

SCRIPT = (Path(__file__).parents[3] / "scripts" / "generate-token.sh").resolve()
_TEST_SECRET = "test-jwt-secret-for-unit-tests"


def _env_with_secret() -> dict:
    """Return an environment with JWT_SECRET set and the venv stripped from PATH.

    Stripping the venv ensures the script resolves to system python3 — the same
    situation a user faces after a fresh clone without activating the venv.
    This faithfully reproduces the ``ModuleNotFoundError: No module named 'jose'``
    failure reported in the issue.
    """
    env = dict(os.environ)
    env["JWT_SECRET"] = _TEST_SECRET

    # Remove any active venv from PATH so `python3` resolves to system Python
    virtual_env = env.pop("VIRTUAL_ENV", None)
    if virtual_env:
        path_parts = env.get("PATH", "").split(os.pathsep)
        env["PATH"] = os.pathsep.join(
            p for p in path_parts if not p.startswith(virtual_env)
        )

    return env


def test_generate_token_exits_successfully():
    """Script must exit 0 when JWT_SECRET is available."""
    result = subprocess.run(
        [str(SCRIPT)],
        capture_output=True,
        text=True,
        env=_env_with_secret(),
    )
    assert result.returncode == 0, (
        f"Script exited with code {result.returncode}.\n"
        f"stderr: {result.stderr}"
    )


def test_generate_token_output_is_three_part_jwt():
    """Script output must be a dot-separated three-part JWT string."""
    result = subprocess.run(
        [str(SCRIPT)],
        capture_output=True,
        text=True,
        env=_env_with_secret(),
    )
    assert result.returncode == 0, f"Script failed:\n{result.stderr}"
    token = result.stdout.strip()
    parts = token.split(".")
    assert len(parts) == 3, f"Expected 3 JWT parts, got: {token!r}"


def test_generate_token_embeds_customer_id_claim():
    """JWT payload must contain the customer_id passed as argument."""
    customer_id = "00000000-0000-0000-0000-000000000042"
    result = subprocess.run(
        [str(SCRIPT), customer_id],
        capture_output=True,
        text=True,
        env=_env_with_secret(),
    )
    assert result.returncode == 0, f"Script failed:\n{result.stderr}"
    token = result.stdout.strip()

    # Decode the payload segment (second JWT part)
    payload_b64 = token.split(".")[1]
    payload_b64 += "=" * (4 - len(payload_b64) % 4)  # restore padding
    payload = json.loads(base64.urlsafe_b64decode(payload_b64))

    assert payload.get("customer_id") == customer_id, (
        f"customer_id claim missing or wrong. payload={payload}"
    )


def test_generate_token_uses_default_customer_id_when_no_argument():
    """When called without arguments the script uses the documented default UUID."""
    default_id = "00000000-0000-0000-0000-000000000001"
    result = subprocess.run(
        [str(SCRIPT)],
        capture_output=True,
        text=True,
        env=_env_with_secret(),
    )
    assert result.returncode == 0, f"Script failed:\n{result.stderr}"
    token = result.stdout.strip()

    payload_b64 = token.split(".")[1]
    payload_b64 += "=" * (4 - len(payload_b64) % 4)
    payload = json.loads(base64.urlsafe_b64decode(payload_b64))

    assert payload.get("customer_id") == default_id
