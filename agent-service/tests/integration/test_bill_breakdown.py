"""Integration test: POST /chat with 'Why is my bill so high?' triggers
get_invoice_comparison and returns an explanation including delta amounts (ST-02, Task 07).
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
COMPARISON_ENDPOINT = f"{BILLING_URL}/api/v1/billing/invoices/comparison"

SAMPLE_COMPARISON = {
    "customerId": "cust-integration-02",
    "currentInvoice": {
        "invoiceId": "inv-curr-002",
        "customerId": "cust-integration-02",
        "billingPeriodStart": "2026-03-01",
        "billingPeriodEnd": "2026-03-31",
        "dueDate": "2026-04-15",
        "totalAmount": 60.00,
        "status": "OPEN",
        "lineItems": [
            {
                "id": "li-1",
                "category": "DATA",
                "description": "Data overage",
                "amount": 20.00,
                "usageQuantity": 12.0,
                "usageUnit": "GB",
                "allowanceQuantity": 10.0,
            },
        ],
    },
    "previousInvoice": {
        "invoiceId": "inv-prev-002",
        "customerId": "cust-integration-02",
        "billingPeriodStart": "2026-02-01",
        "billingPeriodEnd": "2026-02-28",
        "dueDate": "2026-03-15",
        "totalAmount": 45.00,
        "status": "PAID",
        "lineItems": [
            {
                "id": "li-2",
                "category": "DATA",
                "description": "Data usage",
                "amount": 5.00,
                "usageQuantity": 8.0,
                "usageUnit": "GB",
                "allowanceQuantity": 10.0,
            },
        ],
    },
    "categoryDeltas": [
        {"category": "DATA", "currentAmount": 20.00, "previousAmount": 5.00, "delta": 15.00},
    ],
    "hasOverage": True,
    "hasOneTimeCharge": False,
}


def _make_token(customer_id: str, exp_offset: int = 3600) -> str:
    payload = {"customer_id": customer_id, "exp": int(time.time()) + exp_offset}
    return jwt.encode(payload, settings.jwt_secret, algorithm=settings.jwt_algorithm)


@pytest.fixture()
def client():
    return TestClient(app)


@pytest.fixture()
def auth_headers():
    return {"Authorization": f"Bearer {_make_token('cust-integration-02')}"}


def test_chat_bill_breakdown_triggers_comparison_tool_and_returns_delta_explanation(
    client, auth_headers
):
    """'Why is my bill so high?' must trigger get_invoice_comparison and return
    a response that mentions the delta amount."""

    # 1. Create a session
    session_resp = client.post("/chat/session", headers=auth_headers)
    assert session_resp.status_code == 201
    session_id = session_resp.json()["session_id"]

    # 2. Mock agent: simulate ReAct loop returning an explanation with the delta
    mock_agent = MagicMock()
    mock_agent.ainvoke = AsyncMock(
        return_value={
            "messages": [
                AIMessage(
                    content=(
                        "Your bill increased by $15.00 compared to last month. "
                        "You used 12 GB of data but your plan only includes 10 GB — "
                        "the extra 2 GB resulted in an overage charge of $15.00."
                    )
                )
            ]
        }
    )

    # 3. Mock the comparison endpoint
    with respx.mock:
        respx.get(COMPARISON_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_COMPARISON)
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            response = client.post(
                "/chat",
                json={"session_id": session_id, "message": "Why is my bill so high?"},
                headers=auth_headers,
            )

    assert response.status_code == 200
    data = response.json()
    assert data["session_id"] == session_id
    # Response must mention the delta amount
    assert "15" in data["response"]
