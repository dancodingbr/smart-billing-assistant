"""BDD acceptance tests for US-02 — Understand Bill Breakdown."""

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

scenarios("features/us02_bill_breakdown.feature")

SAMPLE_COMPARISON = {
    "customerId": "cust-bdd-001",
    "hasOverage": True,
    "hasOneTimeCharge": False,
    "categoryDeltas": [
        {"category": "DATA", "currentAmount": 20.00, "previousAmount": 5.00, "delta": 15.00}
    ],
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
    "the billing service returns a comparison with a data overage",
    target_fixture="comparison_stub",
)
def comparison_stub():
    return SAMPLE_COMPARISON


@when('the customer asks "Why is my bill so high this month?"', target_fixture="chat_response")
def ask_bill_breakdown(bdd_client, bdd_auth_headers, session_ctx):
    mock_agent = _mock_agent_response(
        "Your bill is higher this month due to a data overage. "
        "You used 12 GB but your plan includes 10 GB — the 2 GB overage cost $15.00."
    )
    with respx.mock:
        respx.get(f"{BILLING_URL}/api/v1/billing/invoices/comparison").mock(
            return_value=httpx.Response(200, json=SAMPLE_COMPARISON)
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            return bdd_client.post(
                "/chat",
                json={
                    "session_id": session_ctx["session_id"],
                    "message": "Why is my bill so high this month?",
                },
                headers=bdd_auth_headers,
            )


@then("the chat response status is 200")
def chat_status_ok(chat_response):
    assert chat_response.status_code == 200


@then("the agent response mentions overage")
def response_mentions_overage(chat_response):
    body = chat_response.json()["response"].lower()
    assert "overage" in body or "exceeded" in body or "over" in body
