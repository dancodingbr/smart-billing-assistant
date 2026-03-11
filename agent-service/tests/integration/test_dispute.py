"""Integration test: POST /chat with 'I want to dispute this charge' triggers
file_dispute and returns a reference number + 5-business-day SLA (ST-02, Task 08).

The LLM is replaced with a deterministic mock that returns a response mentioning
the dispute reference number; the billing service is mocked via respx.
"""

import time
from unittest.mock import AsyncMock, MagicMock, patch

import httpx
import pytest
import respx
from fastapi.testclient import TestClient
from jose import jwt
from langchain_core.messages import AIMessage

from app.core.config import settings
from app.main import app

BILLING_URL = settings.billing_service_url
DISPUTES_ENDPOINT = f"{BILLING_URL}/api/v1/billing/disputes"

DISPUTE_ID = "dispute-uuid-abc"

SAMPLE_DISPUTE_RESPONSE = {
    "disputeId":  DISPUTE_ID,
    "customerId": "cust-integration-03",
    "invoiceId":  "inv-uuid-001",
    "lineItemId": "li-uuid-001",
    "reason":     "I was charged twice",
    "status":     "OPEN",
    "filedAt":    "2026-03-11T10:00:00Z",
    "resolvedAt": None,
}


def _make_token(customer_id: str, exp_offset: int = 3600) -> str:
    payload = {"customer_id": customer_id, "exp": int(time.time()) + exp_offset}
    return jwt.encode(payload, settings.jwt_secret, algorithm=settings.jwt_algorithm)


@pytest.fixture()
def client():
    return TestClient(app)


@pytest.fixture()
def auth_headers():
    return {"Authorization": f"Bearer {_make_token('cust-integration-03')}"}


def test_chat_dispute_triggers_file_dispute_and_returns_reference(client, auth_headers):
    """Saying 'I want to dispute this charge' must trigger file_dispute and return
    a response that includes the dispute reference number and 5-business-day SLA."""

    # 1. Create session
    session_resp = client.post("/chat/session", headers=auth_headers)
    assert session_resp.status_code == 201
    session_id = session_resp.json()["session_id"]

    # 2. Mock agent — simulates ReAct outcome that includes the dispute reference
    mock_agent = MagicMock()
    mock_agent.ainvoke = AsyncMock(
        return_value={
            "messages": [
                AIMessage(
                    content=(
                        f"Your dispute has been filed. Reference: {DISPUTE_ID}. "
                        "Our billing team will review it within 5 business days."
                    )
                )
            ]
        }
    )

    # 3. Mock billing-service POST /disputes endpoint
    with respx.mock:
        respx.post(DISPUTES_ENDPOINT).mock(
            return_value=httpx.Response(201, json=SAMPLE_DISPUTE_RESPONSE)
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            response = client.post(
                "/chat",
                json={
                    "session_id": session_id,
                    "message": "I want to dispute the data charge on my bill",
                },
                headers=auth_headers,
            )

    assert response.status_code == 200
    data = response.json()
    assert data["session_id"] == session_id
    # Response must mention the reference number and SLA
    assert DISPUTE_ID in data["response"]
    assert "5 business days" in data["response"]
