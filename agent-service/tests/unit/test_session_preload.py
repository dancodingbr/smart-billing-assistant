"""Unit tests for US-06 session pre-load (Task 11, ST-01).

Verifies:
- POST /chat/session eagerly calls billing and provisioning APIs
- Pre-loaded data is stored in the Session object
- Tools return cached data without HTTP calls when pre-loaded
- Tools fall through to the API when no pre-load is provided
"""

import time

import httpx
import pytest
import respx
from fastapi.testclient import TestClient
from jose import jwt

from app.core.config import settings
from app.main import app
from app.tools.billing import make_billing_tools
from app.tools.provisioning import make_provisioning_tools

BILLING_URL = settings.billing_service_url
PROVISIONING_URL = settings.provisioning_service_url
INVOICE_ENDPOINT = f"{BILLING_URL}/api/v1/billing/invoices/current"
PLANS_ENDPOINT = f"{PROVISIONING_URL}/api/v1/provisioning/plans/eligible"

SAMPLE_INVOICE = {
    "invoiceId": "inv-us06-001",
    "customerId": "cust-us06",
    "billingPeriodStart": "2026-03-01",
    "billingPeriodEnd": "2026-03-31",
    "dueDate": "2026-04-15",
    "totalAmount": 89.99,
    "status": "OPEN",
    "lineItems": [
        {"id": "li-1", "category": "PLAN_FEE", "description": "Standard Plan", "amount": 40.00},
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
    return {"Authorization": f"Bearer {_make_token('cust-us06')}"}


# ---------------------------------------------------------------------------
# Session pre-load: APIs are called eagerly on POST /chat/session
# ---------------------------------------------------------------------------


def test_create_session_calls_billing_invoice_api(client, auth_headers):
    """Session creation must eagerly call the billing invoice endpoint."""
    with respx.mock:
        invoice_route = respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        respx.get(PLANS_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PLANS)
        )

        resp = client.post("/chat/session", headers=auth_headers)

    assert resp.status_code == 201
    assert invoice_route.called


def test_create_session_calls_provisioning_plans_api(client, auth_headers):
    """Session creation must eagerly call the provisioning eligible-plans endpoint."""
    with respx.mock:
        respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        plans_route = respx.get(PLANS_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PLANS)
        )

        resp = client.post("/chat/session", headers=auth_headers)

    assert resp.status_code == 201
    assert plans_route.called


def test_create_session_stores_invoice_in_session(client, auth_headers):
    """Pre-loaded invoice is stored in the session object."""
    from app.agent.sessions import session_store

    with respx.mock:
        respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        respx.get(PLANS_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PLANS)
        )

        resp = client.post("/chat/session", headers=auth_headers)
        session_id = resp.json()["session_id"]
        session = session_store._sessions[session_id]

    assert session.current_invoice == SAMPLE_INVOICE


def test_create_session_stores_plans_in_session(client, auth_headers):
    """Pre-loaded eligible plans are stored in the session object."""
    from app.agent.sessions import session_store

    with respx.mock:
        respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        respx.get(PLANS_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PLANS)
        )

        resp = client.post("/chat/session", headers=auth_headers)
        session_id = resp.json()["session_id"]
        session = session_store._sessions[session_id]

    assert session.eligible_plans == SAMPLE_PLANS


# ---------------------------------------------------------------------------
# Tools use pre-loaded data without making additional HTTP calls
# ---------------------------------------------------------------------------


@pytest.mark.asyncio
async def test_get_current_invoice_returns_preloaded_data_without_http_call():
    """When a pre-loaded invoice is provided to make_billing_tools, the
    get_current_invoice tool must return the cached data without calling the API."""
    tools = make_billing_tools("cust-us06", preloaded_invoice=SAMPLE_INVOICE)
    get_invoice = next(t for t in tools if t.name == "get_current_invoice")

    with respx.mock:
        # No routes registered — any HTTP call would raise a ConnectionError
        result = await get_invoice.ainvoke({})

    assert result["status"] == "found"
    assert result["invoice"] == SAMPLE_INVOICE


@pytest.mark.asyncio
async def test_get_eligible_plans_returns_preloaded_data_without_http_call():
    """When pre-loaded plans are provided to make_provisioning_tools, the
    get_eligible_plans tool must return the cached data without calling the API."""
    tools = make_provisioning_tools("cust-us06", preloaded_plans=SAMPLE_PLANS)
    get_plans = next(t for t in tools if t.name == "get_eligible_plans")

    with respx.mock:
        result = await get_plans.ainvoke({})

    assert result["status"] == "found"
    assert result["eligible_plans"] == SAMPLE_PLANS


@pytest.mark.asyncio
async def test_get_current_invoice_falls_through_to_api_without_preload():
    """Without a pre-loaded invoice, the tool must call the billing API."""
    tools = make_billing_tools("cust-us06")
    get_invoice = next(t for t in tools if t.name == "get_current_invoice")

    with respx.mock:
        invoice_route = respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        result = await get_invoice.ainvoke({})

    assert result["status"] == "found"
    assert invoice_route.called


@pytest.mark.asyncio
async def test_get_eligible_plans_falls_through_to_api_without_preload():
    """Without pre-loaded plans, the tool must call the provisioning API."""
    tools = make_provisioning_tools("cust-us06")
    get_plans = next(t for t in tools if t.name == "get_eligible_plans")

    with respx.mock:
        plans_route = respx.get(PLANS_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PLANS)
        )
        result = await get_plans.ainvoke({})

    assert result["status"] == "found"
    assert plans_route.called
