"""Unit tests for get_payment_status tool (Task 10 / US-05).

All HTTP calls are intercepted via respx; no real network traffic.
"""

import httpx
import pytest
import respx

from app.core.config import settings
from app.tools.billing import make_billing_tools

CUSTOMER_ID = "cust-test-payment-05"
BILLING_URL = settings.billing_service_url
PAYMENT_ENDPOINT = f"{BILLING_URL}/api/v1/billing/payments/status"

SAMPLE_PAYMENT_PAID = {
    "paymentId": "pay-uuid-001",
    "customerId": CUSTOMER_ID,
    "invoiceId": "inv-uuid-001",
    "status": "PAID",
    "amount": 89.99,
    "dueDate": "2026-03-15",
    "paidAt": "2026-03-10T14:00:00Z",
    "lastUpdatedAt": "2026-03-10T14:00:00Z",
    "overdue": False,
}

SAMPLE_PAYMENT_PENDING = {
    "paymentId": "pay-uuid-002",
    "customerId": CUSTOMER_ID,
    "invoiceId": None,
    "status": "PENDING",
    "amount": 89.99,
    "dueDate": "2026-04-20",
    "paidAt": None,
    "lastUpdatedAt": "2026-03-12T09:00:00Z",
    "overdue": False,
}

SAMPLE_PAYMENT_OUTSTANDING_OVERDUE = {
    "paymentId": "pay-uuid-003",
    "customerId": CUSTOMER_ID,
    "invoiceId": None,
    "status": "OUTSTANDING",
    "amount": 120.00,
    "dueDate": "2026-03-05",
    "paidAt": None,
    "lastUpdatedAt": "2026-03-12T09:00:00Z",
    "overdue": True,
}


def _get_payment_tool():
    tools = make_billing_tools(CUSTOMER_ID)
    return next(t for t in tools if t.name == "get_payment_status")


# ── S1: PAID status ───────────────────────────────────────────────────────────

@pytest.mark.asyncio
async def test_get_payment_status_s1_paid():
    tool = _get_payment_tool()
    with respx.mock:
        respx.get(PAYMENT_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PAYMENT_PAID)
        )
        result = await tool.ainvoke({})

    assert result["status"] == "found"
    assert result["payment"]["status"] == "PAID"
    assert result["payment"]["overdue"] is False
    assert result["last_updated"] == "2026-03-10T14:00:00Z"


# ── S2: PENDING status ────────────────────────────────────────────────────────

@pytest.mark.asyncio
async def test_get_payment_status_s2_pending():
    tool = _get_payment_tool()
    with respx.mock:
        respx.get(PAYMENT_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PAYMENT_PENDING)
        )
        result = await tool.ainvoke({})

    assert result["status"] == "found"
    assert result["payment"]["status"] == "PENDING"
    assert result["payment"]["overdue"] is False
    assert result["last_updated"] == "2026-03-12T09:00:00Z"


# ── S3: OUTSTANDING overdue ───────────────────────────────────────────────────

@pytest.mark.asyncio
async def test_get_payment_status_s3_outstanding_overdue():
    tool = _get_payment_tool()
    with respx.mock:
        respx.get(PAYMENT_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PAYMENT_OUTSTANDING_OVERDUE)
        )
        result = await tool.ainvoke({})

    assert result["status"] == "found"
    assert result["payment"]["status"] == "OUTSTANDING"
    assert result["payment"]["overdue"] is True
    assert result["payment"]["amount"] == 120.00


# ── 404 when no payment record ────────────────────────────────────────────────

@pytest.mark.asyncio
async def test_get_payment_status_404_not_found():
    tool = _get_payment_tool()
    with respx.mock:
        respx.get(PAYMENT_ENDPOINT).mock(
            return_value=httpx.Response(404, json={})
        )
        result = await tool.ainvoke({})

    assert result["status"] == "not_found"


# ── Customer ID is passed as query param ─────────────────────────────────────

@pytest.mark.asyncio
async def test_get_payment_status_passes_customer_id():
    tool = _get_payment_tool()
    with respx.mock:
        route = respx.get(PAYMENT_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_PAYMENT_PAID)
        )
        await tool.ainvoke({})

    assert route.called
    assert route.calls[0].request.url.params["customerId"] == CUSTOMER_ID
