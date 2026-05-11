"""Unit tests for POST /auth/demo-token (US-07 ST-01)."""

from unittest.mock import patch

from fastapi.testclient import TestClient
from jose import jwt

from app.main import app

client = TestClient(app)


def _decode(token: str) -> dict:
    from app.core.config import settings

    return jwt.decode(token, settings.jwt_secret, algorithms=[settings.jwt_algorithm])


# ── DEMO_MODE=true, valid customer_id → 200 ──────────────────────────────────


def test_demo_token_returns_200_with_valid_customer_id():
    with patch("app.api.auth.settings") as mock_settings:
        mock_settings.demo_mode = True
        mock_settings.jwt_secret = "test-secret"
        mock_settings.jwt_algorithm = "HS256"
        resp = client.post("/auth/demo-token", json={"customer_id": "cust-123"})

    assert resp.status_code == 200
    body = resp.json()
    assert "access_token" in body
    assert body["token_type"] == "bearer"


def test_demo_token_jwt_contains_customer_id_claim():
    with patch("app.api.auth.settings") as mock_settings:
        mock_settings.demo_mode = True
        mock_settings.jwt_secret = "test-secret"
        mock_settings.jwt_algorithm = "HS256"
        resp = client.post("/auth/demo-token", json={"customer_id": "cust-456"})

    assert resp.status_code == 200
    payload = _decode(resp.json()["access_token"])
    assert payload["customer_id"] == "cust-456"


# ── DEMO_MODE=false → 403 ────────────────────────────────────────────────────


def test_demo_token_returns_403_when_demo_mode_disabled():
    with patch("app.api.auth.settings") as mock_settings:
        mock_settings.demo_mode = False
        resp = client.post("/auth/demo-token", json={"customer_id": "cust-123"})

    assert resp.status_code == 403


# ── Empty customer_id → 400 ──────────────────────────────────────────────────


def test_demo_token_returns_400_for_empty_customer_id():
    with patch("app.api.auth.settings") as mock_settings:
        mock_settings.demo_mode = True
        mock_settings.jwt_secret = "test-secret"
        mock_settings.jwt_algorithm = "HS256"
        resp = client.post("/auth/demo-token", json={"customer_id": ""})

    assert resp.status_code == 400
