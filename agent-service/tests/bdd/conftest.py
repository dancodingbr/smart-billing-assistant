"""Shared fixtures for pytest-bdd acceptance tests."""
import time
from unittest.mock import AsyncMock, MagicMock, patch

import httpx
import pytest
import respx
from fastapi.testclient import TestClient
from jose import jwt
from langchain_core.messages import AIMessage

from app.core.config import settings
from app.main import app

BILLING_URL = settings.billing_service_url
PROVISIONING_URL = settings.provisioning_service_url

SAMPLE_INVOICE = {
    "invoiceId": "inv-bdd-001",
    "customerId": "cust-bdd-001",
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
        }
    ],
}

SAMPLE_ELIGIBLE_PLANS = {
    "customerId": "cust-bdd-001",
    "eligiblePlans": [
        {"planId": "plan-basic", "name": "Basic Plan", "monthlyFee": 30.00},
        {"planId": "plan-standard", "name": "Standard Plan", "monthlyFee": 50.00},
    ],
}


def _make_token(customer_id: str = "cust-bdd-001", exp_offset: int = 3600) -> str:
    payload = {"customer_id": customer_id, "exp": int(time.time()) + exp_offset}
    return jwt.encode(payload, settings.jwt_secret, algorithm=settings.jwt_algorithm)


@pytest.fixture()
def bdd_client():
    return TestClient(app)


@pytest.fixture()
def bdd_auth_headers():
    return {"Authorization": f"Bearer {_make_token()}"}


def _mock_agent_response(text: str) -> MagicMock:
    """Build a mock agent that returns a fixed AIMessage."""
    mock = MagicMock()
    mock.ainvoke = AsyncMock(
        return_value={"messages": [AIMessage(content=text)]}
    )
    return mock


@pytest.fixture()
def bdd_scenario_state():
    """Mutable dict shared across steps in a single scenario."""
    return {}
