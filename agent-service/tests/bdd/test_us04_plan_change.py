"""BDD acceptance tests for US-04 — Request a Plan Change."""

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

scenarios("features/us04_plan_change.feature")

SAMPLE_CHANGE_RESULT = {
    "customerId": "cust-bdd-001",
    "planId": "plan-standard",
    "changeType": "UPGRADE",
    "status": "APPLIED",
    "effectiveDate": "2026-03-14",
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


@given("the provisioning service applies an upgrade immediately", target_fixture="upgrade_stub")
def upgrade_stub():
    return SAMPLE_CHANGE_RESULT


@when('the customer asks "I want to upgrade my plan"', target_fixture="chat_response")
def ask_upgrade(bdd_client, bdd_auth_headers, session_ctx):
    mock_agent = _mock_agent_response(
        "Your plan has been upgraded to the Standard Plan. "
        "The change is effective immediately and the prorated difference"
        " will appear on your next invoice."
    )
    with respx.mock:
        respx.post(f"{PROVISIONING_URL}/api/v1/provisioning/plans/change").mock(
            return_value=httpx.Response(200, json=SAMPLE_CHANGE_RESULT)
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            return bdd_client.post(
                "/chat",
                json={
                    "session_id": session_ctx["session_id"],
                    "message": "I want to upgrade my plan",
                },
                headers=bdd_auth_headers,
            )


@then("the chat response status is 200")
def chat_status_ok(chat_response):
    assert chat_response.status_code == 200


@then("the agent response confirms the upgrade")
def response_confirms_upgrade(chat_response):
    body = chat_response.json()["response"].lower()
    assert "upgrade" in body or "upgraded" in body or "standard" in body
