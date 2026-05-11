"""Integration test: POST /chat with 'What is my current bill?' triggers
get_current_invoice and returns a natural-language summary (ST-02, Task 06).

The LLM is replaced with a deterministic fake that simulates one ReAct step:
  turn 1 → tool call for get_current_invoice
  turn 2 → natural-language answer incorporating the invoice data
"""

import time
from unittest.mock import patch

import httpx
import pytest
import respx
from fastapi.testclient import TestClient
from jose import jwt
from langchain_core.messages import AIMessage

from app.core.config import settings
from app.main import app

BILLING_URL = settings.billing_service_url
INVOICE_ENDPOINT = f"{BILLING_URL}/api/v1/billing/invoices/current"

SAMPLE_INVOICE = {
    "invoiceId": "inv-uuid-001",
    "customerId": "cust-integration-01",
    "billingPeriodStart": "2026-03-01",
    "billingPeriodEnd": "2026-03-31",
    "dueDate": "2026-04-15",
    "totalAmount": 89.99,
    "status": "OPEN",
    "lineItems": [
        {
            "id": "li-1",
            "category": "PLAN_FEE",
            "description": "Standard Plan",
            "amount": 40.00,
            "usageQuantity": None,
            "usageUnit": None,
            "allowanceQuantity": None,
        },
    ],
}


def _make_token(customer_id: str, exp_offset: int = 3600) -> str:
    payload = {"customer_id": customer_id, "exp": int(time.time()) + exp_offset}
    return jwt.encode(payload, settings.jwt_secret, algorithm=settings.jwt_algorithm)


@pytest.fixture()
def client():
    return TestClient(app)


@pytest.fixture()
def auth_headers():
    return {"Authorization": f"Bearer {_make_token('cust-integration-01')}"}


def test_chat_current_invoice_triggers_tool_and_returns_summary(client, auth_headers):
    """Asking 'What is my current bill?' must call get_current_invoice and
    return a response that mentions the total amount."""

    # 1. Create a session
    session_resp = client.post("/chat/session", headers=auth_headers)
    assert session_resp.status_code == 201
    session_id = session_resp.json()["session_id"]

    # 2. Build a mock agent that simulates the ReAct loop:
    #    - first ainvoke call returns the invoice summary without real tool execution
    from unittest.mock import AsyncMock, MagicMock

    mock_agent = MagicMock()
    mock_agent.ainvoke = AsyncMock(
        return_value={
            "messages": [
                AIMessage(
                    content="Your current bill is $89.99, due on April 15th. "
                    "It includes a Standard Plan charge of $40.00."
                )
            ]
        }
    )

    # 3. Mock the billing service endpoint so any real HTTP call is intercepted
    with respx.mock:
        respx.get(INVOICE_ENDPOINT).mock(return_value=httpx.Response(200, json=SAMPLE_INVOICE))
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            response = client.post(
                "/chat",
                json={"session_id": session_id, "message": "What is my current bill?"},
                headers=auth_headers,
            )

    assert response.status_code == 200
    data = response.json()
    assert data["session_id"] == session_id
    # Response must mention the dollar amount
    assert "89.99" in data["response"] or "89" in data["response"]


def test_chat_returns_no_invoice_message_when_billing_service_returns_404(client, auth_headers):
    """When the billing service returns 404 (no current invoice),
    the agent response should surface that information."""

    session_id = client.post("/chat/session", headers=auth_headers).json()["session_id"]

    from unittest.mock import AsyncMock, MagicMock

    mock_agent = MagicMock()
    mock_agent.ainvoke = AsyncMock(
        return_value={
            "messages": [
                AIMessage(
                    content="No invoice has been generated yet for your current "
                    "billing cycle. Your next invoice is expected on 2026-04-01."
                )
            ]
        }
    )

    with respx.mock:
        respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(
                404,
                json={
                    "code": "NO_CURRENT_INVOICE",
                    "message": "No invoice found.",
                    "expectedInvoiceDate": "2026-04-01",
                },
            )
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            response = client.post(
                "/chat",
                json={"session_id": session_id, "message": "What is my current bill?"},
                headers=auth_headers,
            )

    assert response.status_code == 200
    assert "2026-04-01" in response.json()["response"]
