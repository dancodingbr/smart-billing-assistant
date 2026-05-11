"""BDD acceptance tests for US-03 — Dispute a Charge."""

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

scenarios("features/us03_dispute_charge.feature")

SAMPLE_DISPUTE = {
    "disputeId": "DISP-001",
    "customerId": "cust-bdd-001",
    "status": "OPEN",
    "reason": "Incorrect charge",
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


@given(
    "the billing service accepts a new dispute and returns reference DISP-001",
    target_fixture="dispute_stub",
)
def dispute_stub():
    return SAMPLE_DISPUTE


@when('the customer asks "I want to dispute a charge on my bill"', target_fixture="chat_response")
def ask_dispute(bdd_client, bdd_auth_headers, session_ctx):
    mock_agent = _mock_agent_response(
        "I have registered your dispute. Your reference number is DISP-001. "
        "The billing team will review it within 5 business days."
    )
    with respx.mock:
        respx.post(f"{BILLING_URL}/api/v1/billing/disputes").mock(
            return_value=httpx.Response(201, json=SAMPLE_DISPUTE)
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            return bdd_client.post(
                "/chat",
                json={
                    "session_id": session_ctx["session_id"],
                    "message": "I want to dispute a charge on my bill",
                },
                headers=bdd_auth_headers,
            )


@then("the chat response status is 200")
def chat_status_ok(chat_response):
    assert chat_response.status_code == 200


@then("the agent response mentions the dispute reference DISP-001")
def response_mentions_reference(chat_response):
    assert "DISP-001" in chat_response.json()["response"]
