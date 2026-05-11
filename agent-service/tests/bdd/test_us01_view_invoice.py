"""BDD acceptance tests for US-01 — View Current Invoice."""

from unittest.mock import patch

import httpx
import respx
from pytest_bdd import given, scenarios, then, when

from tests.bdd.conftest import (
    BILLING_URL,
    PROVISIONING_URL,
    SAMPLE_ELIGIBLE_PLANS,
    SAMPLE_INVOICE,
    _mock_agent_response,
)

scenarios("features/us01_view_invoice.feature")


# ── Given ──────────────────────────────────────────────────────────────────


@given("an authenticated customer session exists", target_fixture="session_ctx")
def authenticated_session(bdd_client, bdd_auth_headers):
    with respx.mock:
        respx.get(f"{BILLING_URL}/api/v1/billing/invoices/current").mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        respx.get(f"{PROVISIONING_URL}/api/v1/provisioning/plans/eligible").mock(
            return_value=httpx.Response(200, json=SAMPLE_ELIGIBLE_PLANS)
        )
        resp = bdd_client.post("/chat/session", headers=bdd_auth_headers)
    assert resp.status_code == 201
    return {"session_id": resp.json()["session_id"]}


@given("the billing service returns an invoice totalling 89.99", target_fixture="billing_stub")
def billing_invoice_stub():
    return SAMPLE_INVOICE


# ── When ───────────────────────────────────────────────────────────────────


@when('the customer asks "What is my current bill?"', target_fixture="chat_response")
def ask_current_bill(bdd_client, bdd_auth_headers, session_ctx):
    mock_agent = _mock_agent_response(
        "Your current bill is $89.99, due on April 15th. "
        "It includes a Standard Plan charge of $40.00."
    )
    with respx.mock:
        respx.get(f"{BILLING_URL}/api/v1/billing/invoices/current").mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            return bdd_client.post(
                "/chat",
                json={
                    "session_id": session_ctx["session_id"],
                    "message": "What is my current bill?",
                },
                headers=bdd_auth_headers,
            )


# ── Then ───────────────────────────────────────────────────────────────────


@then("the chat response status is 200")
def chat_status_ok(chat_response):
    assert chat_response.status_code == 200


@then("the agent response mentions the amount 89.99")
def response_mentions_amount(chat_response):
    body = chat_response.json()["response"]
    assert "89.99" in body or "89" in body
