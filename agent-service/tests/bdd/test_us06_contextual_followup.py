"""BDD acceptance tests for US-06 — Contextual Follow-Up Questions."""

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

scenarios("features/us06_contextual_followup.feature")


@given(
    "an authenticated customer session exists with a pre-loaded invoice",
    target_fixture="session_ctx",
)
def authenticated_session_with_preload(bdd_client, bdd_auth_headers):
    with respx.mock:
        respx.get(f"{BILLING_URL}/api/v1/billing/invoices/current").mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        respx.get(f"{PROVISIONING_URL}/api/v1/provisioning/plans/eligible").mock(
            return_value=httpx.Response(200, json=SAMPLE_ELIGIBLE_PLANS)
        )
        resp = bdd_client.post("/chat/session", headers=bdd_auth_headers)
    assert resp.status_code == 201
    return {"session_id": resp.json()["session_id"], "invoice_fetch_count": 0}


@when('the customer first asks "What is my current bill?"', target_fixture="first_response")
def first_ask(bdd_client, bdd_auth_headers, session_ctx):
    mock_agent = _mock_agent_response("Your current bill is $89.99, due on April 15th.")
    with respx.mock:
        invoice_route = respx.get(f"{BILLING_URL}/api/v1/billing/invoices/current").mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            resp = bdd_client.post(
                "/chat",
                json={
                    "session_id": session_ctx["session_id"],
                    "message": "What is my current bill?",
                },
                headers=bdd_auth_headers,
            )
        session_ctx["invoice_fetch_count"] = invoice_route.call_count
    return resp


@when('the customer then asks "Why was it so high?"', target_fixture="chat_response")
def second_ask(bdd_client, bdd_auth_headers, session_ctx):
    mock_agent = _mock_agent_response(
        "Based on your invoice of $89.99, the bill includes a Standard Plan fee of $40.00 "
        "and data usage charges."
    )
    with respx.mock:
        invoice_route = respx.get(f"{BILLING_URL}/api/v1/billing/invoices/current").mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        with patch("app.api.chat.get_agent", return_value=mock_agent):
            resp = bdd_client.post(
                "/chat",
                json={"session_id": session_ctx["session_id"], "message": "Why was it so high?"},
                headers=bdd_auth_headers,
            )
        session_ctx["second_invoice_fetch_count"] = invoice_route.call_count
    return resp


@then("the chat response status is 200")
def chat_status_ok(chat_response):
    assert chat_response.status_code == 200


@then("the second response references the invoice without re-fetching it")
def second_response_uses_cached_data(chat_response, session_ctx):
    # The second response should reference invoice data
    body = chat_response.json()["response"].lower()
    assert "89.99" in body or "invoice" in body or "bill" in body
    # The invoice endpoint should NOT have been called again on the second turn
    # (data is available from session pre-load or first turn context)
    assert session_ctx.get("second_invoice_fetch_count", 0) == 0
