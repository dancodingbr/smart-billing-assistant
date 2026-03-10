"""Unit tests for JWT validation (ST-07).

Covers:
- Valid token → returns customer_id
- Expired token → 401
- Missing token (invalid credentials) → 401
- Token without customer_id claim → 401
"""

import time

import pytest
from fastapi import HTTPException
from fastapi.security import HTTPAuthorizationCredentials
from jose import jwt

from app.core.config import settings
from app.core.security import validate_jwt


def _make_token(payload: dict) -> str:
    return jwt.encode(payload, settings.jwt_secret, algorithm=settings.jwt_algorithm)


def _creds(token: str) -> HTTPAuthorizationCredentials:
    return HTTPAuthorizationCredentials(scheme="Bearer", credentials=token)


def test_valid_token_returns_customer_id():
    token = _make_token({"customer_id": "cust-123", "exp": int(time.time()) + 3600})
    assert validate_jwt(credentials=_creds(token)) == "cust-123"


def test_expired_token_raises_401():
    token = _make_token({"customer_id": "cust-123", "exp": int(time.time()) - 1})
    with pytest.raises(HTTPException) as exc:
        validate_jwt(credentials=_creds(token))
    assert exc.value.status_code == 401


def test_invalid_token_raises_401():
    with pytest.raises(HTTPException) as exc:
        validate_jwt(credentials=_creds("not.a.valid.jwt"))
    assert exc.value.status_code == 401


def test_missing_customer_id_claim_raises_401():
    token = _make_token({"sub": "user-xyz", "exp": int(time.time()) + 3600})
    with pytest.raises(HTTPException) as exc:
        validate_jwt(credentials=_creds(token))
    assert exc.value.status_code == 401
