"""Unit tests for billing dispute tools (file_dispute, get_dispute_status).

All HTTP calls are intercepted via respx; no real network traffic.
"""

import httpx
import pytest
import respx

from app.core.config import settings
from app.tools.billing import make_billing_tools

CUSTOMER_ID = "cust-test-123"
BILLING_URL = settings.billing_service_url
DISPUTES_ENDPOINT = f"{BILLING_URL}/api/v1/billing/disputes"

INVOICE_ID = "inv-uuid-001"
LINE_ITEM_ID = "li-uuid-001"
DISPUTE_ID = "dispute-uuid-001"

SAMPLE_DISPUTE = {
    "disputeId": DISPUTE_ID,
    "customerId": CUSTOMER_ID,
    "invoiceId": INVOICE_ID,
    "lineItemId": LINE_ITEM_ID,
    "reason": "Charge is incorrect",
    "status": "OPEN",
    "filedAt": "2026-03-11T10:00:00Z",
    "resolvedAt": None,
}


def _get_file_dispute_tool():
    tools = make_billing_tools(CUSTOMER_ID)
    return next(t for t in tools if t.name == "file_dispute")


def _get_dispute_status_tool():
    tools = make_billing_tools(CUSTOMER_ID)
    return next(t for t in tools if t.name == "get_dispute_status")


# ── file_dispute S1: Valid dispute filed ──────────────────────────────────────


@pytest.mark.asyncio
async def test_file_dispute_s1_valid_dispute_returns_filed():
    tool = _get_file_dispute_tool()
    with respx.mock:
        respx.post(DISPUTES_ENDPOINT).mock(return_value=httpx.Response(201, json=SAMPLE_DISPUTE))
        result = await tool.ainvoke(
            {
                "invoice_id": INVOICE_ID,
                "line_item_id": LINE_ITEM_ID,
                "reason": "Charge is incorrect",
            }
        )

    assert result["status"] == "filed"
    assert result["dispute_id"] == DISPUTE_ID
    assert result["sla_days"] == 5


# ── file_dispute S2: Duplicate dispute blocked ────────────────────────────────


@pytest.mark.asyncio
async def test_file_dispute_s2_duplicate_returns_duplicate_status():
    tool = _get_file_dispute_tool()
    with respx.mock:
        respx.post(DISPUTES_ENDPOINT).mock(
            return_value=httpx.Response(
                409,
                json={
                    "code": "DUPLICATE_DISPUTE",
                    "message": "An open dispute already exists for this line item.",
                },
            )
        )
        result = await tool.ainvoke(
            {
                "invoice_id": INVOICE_ID,
                "line_item_id": LINE_ITEM_ID,
                "reason": "Duplicate attempt",
            }
        )

    assert result["status"] == "duplicate"


# ── file_dispute S3: 90-day window expired ────────────────────────────────────


@pytest.mark.asyncio
async def test_file_dispute_s3_window_expired_returns_window_expired():
    tool = _get_file_dispute_tool()
    with respx.mock:
        respx.post(DISPUTES_ENDPOINT).mock(
            return_value=httpx.Response(
                422,
                json={
                    "code": "DISPUTE_WINDOW_EXPIRED",
                    "message": "Dispute window has expired (90 days).",
                },
            )
        )
        result = await tool.ainvoke(
            {
                "invoice_id": INVOICE_ID,
                "line_item_id": LINE_ITEM_ID,
                "reason": "Old charge",
            }
        )

    assert result["status"] == "window_expired"


# ── file_dispute: customer_id is sent in request body ─────────────────────────


@pytest.mark.asyncio
async def test_file_dispute_sends_customer_id_in_body():
    tool = _get_file_dispute_tool()
    with respx.mock:
        route = respx.post(DISPUTES_ENDPOINT).mock(
            return_value=httpx.Response(201, json=SAMPLE_DISPUTE)
        )
        await tool.ainvoke(
            {
                "invoice_id": INVOICE_ID,
                "line_item_id": LINE_ITEM_ID,
                "reason": "Charge is wrong",
            }
        )

    import json

    body = json.loads(route.calls[0].request.content)
    assert body["customerId"] == CUSTOMER_ID
    assert body["lineItemId"] == LINE_ITEM_ID


# ── get_dispute_status: found ─────────────────────────────────────────────────


@pytest.mark.asyncio
async def test_get_dispute_status_found_returns_dispute():
    tool = _get_dispute_status_tool()
    with respx.mock:
        respx.get(f"{DISPUTES_ENDPOINT}/{DISPUTE_ID}").mock(
            return_value=httpx.Response(200, json=SAMPLE_DISPUTE)
        )
        result = await tool.ainvoke({"dispute_id": DISPUTE_ID})

    assert result["status"] == "found"
    assert result["dispute"]["disputeId"] == DISPUTE_ID
    assert result["dispute"]["status"] == "OPEN"


# ── get_dispute_status: not found ─────────────────────────────────────────────


@pytest.mark.asyncio
async def test_get_dispute_status_not_found_returns_not_found():
    tool = _get_dispute_status_tool()
    with respx.mock:
        respx.get(f"{DISPUTES_ENDPOINT}/{DISPUTE_ID}").mock(
            return_value=httpx.Response(404, json={})
        )
        result = await tool.ainvoke({"dispute_id": DISPUTE_ID})

    assert result["status"] == "not_found"
