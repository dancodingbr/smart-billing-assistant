"""Unit tests for provisioning tools (get_eligible_plans, change_plan).

All HTTP calls are intercepted via respx; no real network traffic.
"""

import httpx
import pytest
import respx

from app.core.config import settings
from app.tools.provisioning import make_provisioning_tools

CUSTOMER_ID = "cust-test-prov-001"
PROV_URL = settings.provisioning_service_url
ELIGIBLE_ENDPOINT = f"{PROV_URL}/api/v1/provisioning/plans/eligible"
CHANGE_ENDPOINT = f"{PROV_URL}/api/v1/provisioning/plans/change"

BASIC_PLAN_ID = "00000000-0000-0000-0000-000000000001"
STANDARD_PLAN_ID = "00000000-0000-0000-0000-000000000002"
PREMIUM_PLAN_ID = "00000000-0000-0000-0000-000000000003"

SAMPLE_ELIGIBLE = {
    "customerId": CUSTOMER_ID,
    "currentPlanId": BASIC_PLAN_ID,
    "eligiblePlans": [
        {"id": BASIC_PLAN_ID, "name": "Basic Plan", "tier": 1, "monthlyFee": 20.00},
        {"id": STANDARD_PLAN_ID, "name": "Standard Plan", "tier": 2, "monthlyFee": 40.00},
    ],
}


def _get_eligible_tool():
    return make_provisioning_tools(CUSTOMER_ID)[0]  # get_eligible_plans


def _change_tool():
    return make_provisioning_tools(CUSTOMER_ID)[1]  # change_plan


# ── get_eligible_plans ─────────────────────────────────────────────────────────

@pytest.mark.asyncio
async def test_get_eligible_plans_returns_found():
    tool = _get_eligible_tool()
    with respx.mock:
        respx.get(ELIGIBLE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=SAMPLE_ELIGIBLE)
        )
        result = await tool.ainvoke({})
    assert result["status"] == "found"
    assert len(result["eligible_plans"]["eligiblePlans"]) == 2


@pytest.mark.asyncio
async def test_get_eligible_plans_returns_no_line_on_404():
    tool = _get_eligible_tool()
    with respx.mock:
        respx.get(ELIGIBLE_ENDPOINT).mock(
            return_value=httpx.Response(404, json={"code": "CUSTOMER_LINE_NOT_FOUND",
                                                   "message": "No active line found"})
        )
        result = await tool.ainvoke({})
    assert result["status"] == "no_line"


# ── change_plan – S1: upgrade applied immediately ─────────────────────────────

@pytest.mark.asyncio
async def test_change_plan_upgrade_returns_success():
    tool = _change_tool()
    upgrade_response = {
        "customerId": CUSTOMER_ID,
        "planId": STANDARD_PLAN_ID,
        "changeType": "UPGRADE",
        "status": "APPLIED",
        "effectiveDate": "2026-03-12",
    }
    with respx.mock:
        respx.post(CHANGE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=upgrade_response)
        )
        result = await tool.ainvoke({"plan_id": STANDARD_PLAN_ID})
    assert result["status"] == "success"
    assert result["change"]["changeType"] == "UPGRADE"
    assert result["change"]["status"] == "APPLIED"


# ── change_plan – S2: downgrade scheduled for next cycle ─────────────────────

@pytest.mark.asyncio
async def test_change_plan_downgrade_returns_scheduled():
    tool = _change_tool()
    downgrade_response = {
        "customerId": CUSTOMER_ID,
        "planId": BASIC_PLAN_ID,
        "changeType": "DOWNGRADE",
        "status": "SCHEDULED",
        "effectiveDate": "2026-04-01",
    }
    with respx.mock:
        respx.post(CHANGE_ENDPOINT).mock(
            return_value=httpx.Response(200, json=downgrade_response)
        )
        result = await tool.ainvoke({"plan_id": BASIC_PLAN_ID})
    assert result["status"] == "success"
    assert result["change"]["changeType"] == "DOWNGRADE"
    assert result["change"]["status"] == "SCHEDULED"


# ── change_plan – S3: plan ineligible ────────────────────────────────────────

@pytest.mark.asyncio
async def test_change_plan_returns_ineligible_on_422():
    tool = _change_tool()
    with respx.mock:
        respx.post(CHANGE_ENDPOINT).mock(
            return_value=httpx.Response(422, json={"code": "PLAN_INELIGIBLE",
                                                   "message": "Plan requires 5G flag"})
        )
        result = await tool.ainvoke({"plan_id": PREMIUM_PLAN_ID})
    assert result["status"] == "ineligible"
    assert result["reason"] == "PLAN_INELIGIBLE"


# ── change_plan – S4: delinquency block ──────────────────────────────────────

@pytest.mark.asyncio
async def test_change_plan_returns_blocked_on_delinquency():
    tool = _change_tool()
    with respx.mock:
        respx.post(CHANGE_ENDPOINT).mock(
            return_value=httpx.Response(422, json={"code": "DELINQUENCY_BLOCK",
                                                   "message": "Outstanding balance"})
        )
        result = await tool.ainvoke({"plan_id": STANDARD_PLAN_ID})
    assert result["status"] == "blocked"
    assert result["reason"] == "delinquency"
