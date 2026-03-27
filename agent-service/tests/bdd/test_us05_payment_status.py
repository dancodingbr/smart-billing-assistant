"""BDD acceptance tests for US-05 — Check Payment Status."""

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

scenarios("features/us05_payment_status.feature")

SAMPLE_PAYMENT = {
    "customerId": "cust-bdd-001",
    "status": "PAID",
    "amount": 89.99,
    "dueDate": "2026-03-31",
    "lastUpdatedAt": "2026-03-14T08:00:00Z",
    "overdue": False,
}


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


@given("the billing service returns a PAID payment status", target_fixture="payment_stub")
def payment_stub():
    return SAMPLE_PAYMENT


@when('the customer asks "Did you receive my payment?"', target_fixture="chat_response")
def ask_payment_status(bdd_client, bdd_auth_headers, session_ctx):
    mock_agent = _mock_agent_response(
        "Yes, your payment of $89.99 has been received and applied to your account. "
        "Your account is in good standing. Last updated: 2026-03-14T08:00:00Z."
    )
    with respx.mock:
        respx.get(f"{BILLING_URL}/api/v1/billing/payments/status").mock(
            return_value=httpx.Response(200, json=SAMPLE_PAYMENT)
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            return bdd_client.post(
                "/chat",
                json={
                    "session_id": session_ctx["session_id"],
                    "message": "Did you receive my payment?",
                },
                headers=bdd_auth_headers,
            )


@then("the chat response status is 200")
def chat_status_ok(chat_response):
    assert chat_response.status_code == 200


@then("the agent response confirms the payment was received")
def response_confirms_payment(chat_response):
    body = chat_response.json()["response"].lower()
    assert "payment" in body and ("received" in body or "paid" in body or "good standing" in body)
