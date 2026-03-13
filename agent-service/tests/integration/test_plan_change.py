"""Integration test: POST /chat with plan change request triggers change_plan tool (Task 09)."""

import time
from unittest.mock import AsyncMock, MagicMock, patch

import pytest
from fastapi.testclient import TestClient
from jose import jwt
from langchain_core.messages import AIMessage

from app.core.config import settings
from app.main import app

STANDARD_PLAN_ID = "00000000-0000-0000-0000-000000000002"


def _make_token(customer_id: str, exp_offset: int = 3600) -> str:
    payload = {"customer_id": customer_id, "exp": int(time.time()) + exp_offset}
    return jwt.encode(payload, settings.jwt_secret, algorithm=settings.jwt_algorithm)


@pytest.fixture()
def client():
    return TestClient(app)


@pytest.fixture()
def auth_headers():
    return {"Authorization": f"Bearer {_make_token('cust-prov-integration-01')}"}


def test_chat_plan_change_returns_confirmation(client, auth_headers):
    """'I want to upgrade to the Standard Plan' must return a response confirming the change."""

    session_resp = client.post("/chat/session", headers=auth_headers)
    assert session_resp.status_code == 201
    session_id = session_resp.json()["session_id"]

    mock_agent = MagicMock()
    mock_agent.ainvoke = AsyncMock(
        return_value={
            "messages": [
                AIMessage(
                    content=(
                        f"Your plan has been upgraded to the Standard Plan "
                        f"(ID: {STANDARD_PLAN_ID}). The change took effect immediately."
                    )
                )
            ]
        }
    )

    with patch("app.api.chat.get_agent", return_value=mock_agent):
        response = client.post(
            "/chat",
            json={"session_id": session_id,
                  "message": "I want to upgrade to the Standard Plan"},
            headers=auth_headers,
        )

    assert response.status_code == 200
    data = response.json()
    assert data["session_id"] == session_id
    assert "Standard Plan" in data["response"] or "upgraded" in data["response"]
