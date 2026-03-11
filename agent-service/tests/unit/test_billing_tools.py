"""Unit tests for get_current_invoice tool (ST-02, Task 06).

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

SAMPLE_INVOICE = {
    "invoiceId": "inv-uuid-001",
    "customerId": CUSTOMER_ID,
    "billingPeriodStart": "2026-03-01",
    "billingPeriodEnd": "2026-03-31",
    "dueDate": "2026-04-15",
    "totalAmount": 89.99,
    "status": "OPEN",
    "lineItems": [
        {"id": "li-1", "category": "PLAN_FEE", "description": "Standard Plan",
         "amount": 40.00, "usageQuantity": None, "usageUnit": None, "allowanceQuantity": None},
        {"id": "li-2", "category": "TAX", "description": "TAX charge",
         "amount": 5.99, "usageQuantity": None, "usageUnit": None, "allowanceQuantity": None},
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
        respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_INVOICE)
        )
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
        respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(404, json=no_invoice_body)
        )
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
        respx.get(INVOICE_ENDPOINT).mock(
            return_value=httpx.Response(422, json=suspended_body)
        )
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
