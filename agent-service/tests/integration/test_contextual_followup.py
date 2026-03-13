"""Integration tests for US-06 — Contextual Follow-Up & Session Context Pre-load.

Scenario 1: Two-turn invoice conversation — second turn resolves from session
  state without re-calling get_current_invoice.
Scenario 2: "I want a cheaper plan" uses pre-loaded plan context without
  the agent needing to re-fetch eligible plans.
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
PROVISIONING_URL = settings.provisioning_service_url
INVOICE_ENDPOINT = f"{BILLING_URL}/api/v1/billing/invoices/current"
PLANS_ENDPOINT = f"{PROVISIONING_URL}/api/v1/provisioning/plans/eligible"

SAMPLE_INVOICE = {
    "invoiceId": "inv-us06-int",
    "customerId": "cust-us06-int",
    "billingPeriodStart": "2026-03-01",
    "billingPeriodEnd": "2026-03-31",
    "dueDate": "2026-04-15",
    "totalAmount": 89.99,
    "status": "OPEN",
    "lineItems": [
        {"id": "li-1", "category": "PLAN_FEE", "description": "Standard Plan", "amount": 40.00},
        {"id": "li-2", "category": "DATA", "description": "Data overage", "amount": 30.00},
    ],
}

SAMPLE_PLANS = {
    "currentPlanId": "plan-std-001",
    "eligiblePlans": [
        {"id": "plan-basic-001", "name": "Basic Plan", "tier": "BASIC", "monthlyFee": 30.00},
        {"id": "plan-std-001", "name": "Standard Plan", "tier": "STANDARD", "monthlyFee": 40.00},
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
    return {"Authorization": f"Bearer {_make_token('cust-us06-int')}"}


def test_two_turn_invoice_conversation_invoice_api_called_once(client, auth_headers):
    """First 'What is my bill?', then 'Why was it so high?' — the invoice API
    must be called exactly once (at session creation), not again on subsequent turns."""
    mock_agent = MagicMock()
    mock_agent.ainvoke = AsyncMock(
        side_effect=[
            {"messages": [AIMessage(content="Your bill is $89.99, due April 15th.")]},
            {"messages": [AIMessage(content="The increase was due to a $30 data overage.")]},
        ]
    )

    with respx.mock:
        invoice_route = respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        respx.get(PLANS_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PLANS)
        )

        with patch("app.api.chat.get_agent", return_value=mock_agent):
            # Create session — pre-loads invoice
            session_resp = client.post("/chat/session", headers=auth_headers)
            assert session_resp.status_code == 201
            session_id = session_resp.json()["session_id"]

            # Turn 1: ask about bill
            r1 = client.post(
                "/chat",
                json={"session_id": session_id, "message": "What is my bill?"},
                headers=auth_headers,
            )
            assert r1.status_code == 200
            assert "89.99" in r1.json()["response"]

            # Turn 2: follow-up using implicit reference
            r2 = client.post(
                "/chat",
                json={"session_id": session_id, "message": "Why was it so high?"},
                headers=auth_headers,
            )
            assert r2.status_code == 200
            assert "overage" in r2.json()["response"].lower()

    # Invoice API must have been called exactly once — only at session creation
    assert invoice_route.call_count == 1


def test_cheaper_plan_request_uses_preloaded_plan_context(client, auth_headers):
    """'I want a cheaper plan' — the plans API must be called once at session
    creation; the agent uses the pre-loaded plan context without re-fetching."""
    mock_agent = MagicMock()
    mock_agent.ainvoke = AsyncMock(
        return_value={
            "messages": [
                AIMessage(
                    content=(
                        "Based on your current Standard Plan, the Basic Plan at $30/month "
                        "would save you $10 per month. Would you like to switch?"
                    )
                )
            ]
        }
    )

    with respx.mock:
        respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        plans_route = respx.get(PLANS_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PLANS)
        )

        with patch("app.api.chat.get_agent", return_value=mock_agent):
            session_resp = client.post("/chat/session", headers=auth_headers)
            session_id = session_resp.json()["session_id"]

            response = client.post(
                "/chat",
                json={"session_id": session_id, "message": "I want a cheaper plan"},
                headers=auth_headers,
            )

    assert response.status_code == 200
    body = response.json()["response"].lower()
    # Response references a cheaper plan option
    assert "basic" in body or "$30" in body

    # Plans API called only once — at session creation, not during chat
    assert plans_route.call_count == 1
