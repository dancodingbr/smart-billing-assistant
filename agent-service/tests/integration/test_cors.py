"""Integration test: CORS header present on POST /chat/session (US-07 ST-01)."""

import httpx
import respx
from fastapi.testclient import TestClient
from jose import jwt

from app.core.config import settings
from app.main import app

client = TestClient(app)


def _auth_header() -> dict:
    token = jwt.encode(
        {"customer_id": "cust-test-001"},
        settings.jwt_secret,
        algorithm=settings.jwt_algorithm,
    )
    return {"Authorization": f"Bearer {token}"}


def test_cors_header_present_on_chat_session():
    """POST /chat/session must include Access-Control-Allow-Origin response header."""
    with respx.mock:
        respx.get(f"{settings.billing_service_url}/api/v1/billing/invoices/current").mock(
            return_value=httpx.Response(404)
        )
        respx.get(f"{settings.provisioning_service_url}/api/v1/provisioning/plans/eligible").mock(
            return_value=httpx.Response(404)
        )
        resp = client.post(
            "/chat/session",
            headers={**_auth_header(), "Origin": "http://localhost:3001"},
        )

    assert resp.status_code == 201
    assert "access-control-allow-origin" in resp.headers
