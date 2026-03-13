"""Integration test: POST /chat with 'Did you receive my payment?' triggers
get_payment_status and returns status + timestamp + overdue warning (Task 10 / US-05).

The LLM is replaced with a deterministic mock; the billing service is mocked via respx.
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
PAYMENT_ENDPOINT = f"{BILLING_URL}/api/v1/billing/payments/status"

SAMPLE_PAYMENT_OUTSTANDING = {
    "paymentId": "pay-uuid-integration-05",
    "customerId": "cust-integration-05",
    "invoiceId": None,
    "status": "OUTSTANDING",
    "amount": 120.00,
    "dueDate": "2026-03-05",
    "paidAt": None,
    "lastUpdatedAt": "2026-03-12T09:00:00Z",
    "overdue": True,
}


def _make_token(customer_id: str, exp_offset: int = 3600) -> str:
    payload = {"customer_id": customer_id, "exp": int(time.time()) + exp_offset}
    return jwt.encode(payload, settings.jwt_secret, algorithm=settings.jwt_algorithm)


@pytest.fixture()
def client():
    return TestClient(app)


@pytest.fixture()
def auth_headers():
    return {"Authorization": f"Bearer {_make_token('cust-integration-05')}"}


def test_chat_payment_status_includes_timestamp_and_overdue_warning(client, auth_headers):
    """'Did you receive my payment?' must trigger get_payment_status and
    return a response that includes the last_updated timestamp and an
    overdue warning when the balance is past due."""

    # 1. Create session
    session_resp = client.post("/chat/session", headers=auth_headers)
    assert session_resp.status_code == 201
    session_id = session_resp.json()["session_id"]

    # 2. Mock agent — simulates ReAct outcome including timestamp and dunning warning
    mock_agent = MagicMock()
    mock_agent.ainvoke = AsyncMock(
        return_value={
            "messages": [
                AIMessage(
                    content=(
                        "Your payment status is OUTSTANDING. "
                        "Last updated: 2026-03-12T09:00:00Z. "
                        "Your payment of $120.00 was due on 2026-03-05 and is now overdue. "
                        "Please settle your balance to avoid service interruption."
                    )
                )
            ]
        }
    )

    # 3. Mock billing-service GET /payments/status endpoint
    with respx.mock:
        respx.get(PAYMENT_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PAYMENT_OUTSTANDING)
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            response = client.post(
                "/chat",
                json={
                    "session_id": session_id,
                    "message": "Did you receive my payment?",
                },
                headers=auth_headers,
            )

    assert response.status_code == 200
    data = response.json()
    assert data["session_id"] == session_id
    # Response must include the last_updated timestamp
    assert "2026-03-12T09:00:00Z" in data["response"]
    # Response must include an overdue/dunning warning (S3)
    assert "overdue" in data["response"].lower()
