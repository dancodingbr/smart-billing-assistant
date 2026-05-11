"""Unit tests for billing tools (get_current_invoice, get_invoice_comparison).

All HTTP calls are intercepted via respx; no real network traffic.
"""

import httpx
import pytest
import respx

from app.core.config import settings
from app.tools.billing import make_billing_tools

CUSTOMER_ID = "cust-test-123"
BILLING_URL = settings.billing_service_url
INVOICE_ENDPOINT = f"{BILLING_URL}/api/v1/billing/invoices/current"
COMPARISON_ENDPOINT = f"{BILLING_URL}/api/v1/billing/invoices/comparison"

SAMPLE_INVOICE = {
    "invoiceId": "inv-uuid-001",
    "customerId": CUSTOMER_ID,
    "billingPeriodStart": "2026-03-01",
    "billingPeriodEnd": "2026-03-31",
    "dueDate": "2026-04-15",
    "totalAmount": 89.99,
    "status": "OPEN",
    "lineItems": [
        {
            "id": "li-1",
            "category": "PLAN_FEE",
            "description": "Standard Plan",
            "amount": 40.00,
            "usageQuantity": None,
            "usageUnit": None,
            "allowanceQuantity": None,
        },
        {
            "id": "li-2",
            "category": "TAX",
            "description": "TAX charge",
            "amount": 5.99,
            "usageQuantity": None,
            "usageUnit": None,
            "allowanceQuantity": None,
        },
    ],
}


def _get_tool():
    """Return the get_current_invoice tool bound to CUSTOMER_ID."""
    tools = make_billing_tools(CUSTOMER_ID)
    return tools[0]  # get_current_invoice


# ── S1: Invoice found ─────────────────────────────────────────────────────────


@pytest.mark.asyncio
async def test_get_current_invoice_s1_returns_invoice():
    tool = _get_tool()
    with respx.mock:
        respx.get(INVOICE_ENDPOINT).mock(return_value=httpx.Response(200, json=SAMPLE_INVOICE))
        result = await tool.ainvoke({})

    assert result["status"] == "found"
    assert result["invoice"]["totalAmount"] == 89.99
    assert result["invoice"]["status"] == "OPEN"
    assert len(result["invoice"]["lineItems"]) == 2


# ── S2: No invoice for current cycle ─────────────────────────────────────────


@pytest.mark.asyncio
async def test_get_current_invoice_s2_no_invoice():
    tool = _get_tool()
    no_invoice_body = {
        "code": "NO_CURRENT_INVOICE",
        "message": "No invoice found for current billing cycle.",
        "expectedInvoiceDate": "2026-04-01",
    }
    with respx.mock:
        respx.get(INVOICE_ENDPOINT).mock(return_value=httpx.Response(404, json=no_invoice_body))
        result = await tool.ainvoke({})

    assert result["status"] == "no_current_invoice"
    assert result["expected_invoice_date"] == "2026-04-01"


# ── S3: Account suspended ─────────────────────────────────────────────────────


@pytest.mark.asyncio
async def test_get_current_invoice_s3_account_suspended():
    tool = _get_tool()
    suspended_body = {
        "code": "ACCOUNT_SUSPENDED",
        "message": "Account is suspended. Human agent assistance required.",
        "outstandingBalance": 120.00,
    }
    with respx.mock:
        respx.get(INVOICE_ENDPOINT).mock(return_value=httpx.Response(422, json=suspended_body))
        result = await tool.ainvoke({})

    assert result["status"] == "account_suspended"
    assert result["outstanding_balance"] == 120.00


# ── Customer ID is passed to the billing service ──────────────────────────────


@pytest.mark.asyncio
async def test_get_current_invoice_passes_customer_id_as_query_param():
    tool = _get_tool()
    with respx.mock:
        route = respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
        await tool.ainvoke({})

    assert route.called
    called_request = route.calls[0].request
    assert called_request.url.params["customerId"] == CUSTOMER_ID


# ─────────────────────────────────────────────────────────────────────────────
# get_invoice_comparison tool (Task 07 / US-02)
# ─────────────────────────────────────────────────────────────────────────────

SAMPLE_COMPARISON = {
    "customerId": CUSTOMER_ID,
    "currentInvoice": {
        "invoiceId": "inv-curr-001",
        "customerId": CUSTOMER_ID,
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
        "invoiceId": "inv-prev-001",
        "customerId": CUSTOMER_ID,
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


def _get_comparison_tool():
    """Return the get_invoice_comparison tool bound to CUSTOMER_ID."""
    tools = make_billing_tools(CUSTOMER_ID)
    return next(t for t in tools if t.name == "get_invoice_comparison")


# ── S1: Overage detected ──────────────────────────────────────────────────────


@pytest.mark.asyncio
async def test_get_invoice_comparison_s1_overage_detected():
    tool = _get_comparison_tool()
    with respx.mock:
        respx.get(COMPARISON_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_COMPARISON)
        )
        result = await tool.ainvoke({})

    assert result["status"] == "found"
    assert result["comparison"]["hasOverage"] is True
    assert result["comparison"]["hasOneTimeCharge"] is False
    assert result["comparison"]["categoryDeltas"][0]["delta"] == 15.00


# ── S2: One-time charge detected ─────────────────────────────────────────────


@pytest.mark.asyncio
async def test_get_invoice_comparison_s2_one_time_charge():
    tool = _get_comparison_tool()
    one_time_comparison = {
        **SAMPLE_COMPARISON,
        "categoryDeltas": [
            {
                "category": "PLAN_FEE",
                "currentAmount": 40.00,
                "previousAmount": 40.00,
                "delta": 0.00,
            },
            {
                "category": "ONE_TIME",
                "currentAmount": 30.00,
                "previousAmount": 0.00,
                "delta": 30.00,
            },
        ],
        "hasOverage": False,
        "hasOneTimeCharge": True,
    }
    with respx.mock:
        respx.get(COMPARISON_ENDPOINT).mock(
            return_value=httpx.Response(200, json=one_time_comparison)
        )
        result = await tool.ainvoke({})

    assert result["status"] == "found"
    assert result["comparison"]["hasOneTimeCharge"] is True
    assert result["comparison"]["hasOverage"] is False


# ── S3: No anomaly ────────────────────────────────────────────────────────────


@pytest.mark.asyncio
async def test_get_invoice_comparison_s3_no_anomaly():
    tool = _get_comparison_tool()
    no_anomaly = {
        **SAMPLE_COMPARISON,
        "categoryDeltas": [
            {
                "category": "PLAN_FEE",
                "currentAmount": 40.00,
                "previousAmount": 40.00,
                "delta": 0.00,
            },
        ],
        "hasOverage": False,
        "hasOneTimeCharge": False,
    }
    with respx.mock:
        respx.get(COMPARISON_ENDPOINT).mock(return_value=httpx.Response(200, json=no_anomaly))
        result = await tool.ainvoke({})

    assert result["status"] == "found"
    assert result["comparison"]["hasOverage"] is False
    assert result["comparison"]["hasOneTimeCharge"] is False


# ── Customer ID is passed as query param ─────────────────────────────────────


@pytest.mark.asyncio
async def test_get_invoice_comparison_passes_customer_id():
    tool = _get_comparison_tool()
    with respx.mock:
        route = respx.get(COMPARISON_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_COMPARISON)
        )
        await tool.ainvoke({})

    assert route.called
    assert route.calls[0].request.url.params["customerId"] == CUSTOMER_ID


# ── 404 when no invoice exists ────────────────────────────────────────────────


@pytest.mark.asyncio
async def test_get_invoice_comparison_404_returns_no_invoice_status():
    tool = _get_comparison_tool()
    with respx.mock:
        respx.get(COMPARISON_ENDPOINT).mock(
            return_value=httpx.Response(
                404,
                json={
                    "code": "NO_CURRENT_INVOICE",
                    "message": "No invoice found.",
                    "expectedInvoiceDate": "2026-04-01",
                },
            )
        )
        result = await tool.ainvoke({})

    assert result["status"] == "no_invoice"
    assert result["expected_invoice_date"] == "2026-04-01"
