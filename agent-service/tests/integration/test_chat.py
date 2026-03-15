"""Integration tests for POST /chat/session and POST /chat (ST-08).

Uses FastAPI TestClient (sync) with:
- Mocked LLM (avoids live OpenAI calls)
- respx fixture for future Java-service HTTP mocks (no outbound calls in Task 05)
"""

import time
from unittest.mock import AsyncMock, MagicMock, patch

import pytest
import respx
from fastapi.testclient import TestClient
from jose import jwt
from langchain_core.messages import AIMessage

from app.core.config import settings
from app.main import app


def _make_token(customer_id: str, exp_offset: int = 3600) -> str:
    payload = {"customer_id": customer_id, "exp": int(time.time()) + exp_offset}
    return jwt.encode(payload, settings.jwt_secret, algorithm=settings.jwt_algorithm)


@pytest.fixture()
def client():
    return TestClient(app)


@pytest.fixture()
def auth_headers():
    return {"Authorization": f"Bearer {_make_token('cust-abc')}"}


@pytest.fixture()
def mocked_java_services():
    """respx mock context — no Java calls expected in Task 05, but the fixture
    establishes the pattern used by Tasks 06–11."""
    with respx.mock:
        yield respx


# ---------------------------------------------------------------------------
# POST /chat/session
# ---------------------------------------------------------------------------


def test_create_session_returns_201_and_session_id(client, auth_headers):
    response = client.post("/chat/session", headers=auth_headers)
    assert response.status_code == 201
    data = response.json()
    assert "session_id" in data
    assert isinstance(data["session_id"], str)
    assert len(data["session_id"]) == 36  # UUID format


def test_create_session_without_token_returns_401(client):
    response = client.post("/chat/session")
    assert response.status_code == 401


def test_create_session_with_expired_token_returns_401(client):
    headers = {"Authorization": f"Bearer {_make_token('cust-abc', exp_offset=-1)}"}
    response = client.post("/chat/session", headers=headers)
    assert response.status_code == 401


# ---------------------------------------------------------------------------
# POST /chat
# ---------------------------------------------------------------------------


def test_chat_round_trip(client, auth_headers, mocked_java_services):
    # 1. Create session
    session_resp = client.post("/chat/session", headers=auth_headers)
    assert session_resp.status_code == 201
    session_id = session_resp.json()["session_id"]

    # 2. Mock the agent so we don't call OpenAI
    mock_agent = MagicMock()
    mock_agent.ainvoke = AsyncMock(
        return_value={"messages": [AIMessage(content="Your current bill is $42.00.")]}
    )

    with patch("app.api.chat.get_agent", return_value=mock_agent):
        response = client.post(
            "/chat",
            json={"session_id": session_id, "message": "What is my current bill?"},
            headers=auth_headers,
        )

    assert response.status_code == 200
    data = response.json()
    assert data["session_id"] == session_id
    assert data["response"] == "Your current bill is $42.00."


def test_chat_unknown_session_returns_404(client, auth_headers):
    response = client.post(
        "/chat",
        json={"session_id": "00000000-0000-0000-0000-000000000000", "message": "hi"},
        headers=auth_headers,
    )
    assert response.status_code == 404


def test_chat_without_token_returns_401(client):
    response = client.post(
        "/chat",
        json={"session_id": "some-id", "message": "hi"},
    )
    assert response.status_code == 401


def test_chat_session_belongs_to_different_customer_returns_403(client):
    """Session created by customer A should not be accessible by customer B."""
    headers_a = {"Authorization": f"Bearer {_make_token('cust-A')}"}
    headers_b = {"Authorization": f"Bearer {_make_token('cust-B')}"}

    session_resp = client.post("/chat/session", headers=headers_a)
    session_id = session_resp.json()["session_id"]

    response = client.post(
        "/chat",
        json={"session_id": session_id, "message": "hi"},
        headers=headers_b,
    )
    assert response.status_code == 403


def test_chat_llm_failure_returns_503(client, auth_headers, mocked_java_services):
    """When the LLM raises an exception (e.g. invalid API key, network error),
    the endpoint must return 503 instead of leaking a raw 500 stack trace.

    This reproduces the 'Internal Server Error' a user receives when the stack
    is running but GOOGLE_API_KEY is missing or set to the placeholder default.
    """
    session_resp = client.post("/chat/session", headers=auth_headers)
    assert session_resp.status_code == 201
    session_id = session_resp.json()["session_id"]

    mock_agent = MagicMock()
    mock_agent.ainvoke = AsyncMock(
        side_effect=Exception("API key not valid. Please pass a valid API key.")
    )

    with patch("app.api.chat.get_agent", return_value=mock_agent):
        response = client.post(
            "/chat",
            json={"session_id": session_id, "message": "What is my current bill?"},
            headers=auth_headers,
        )

    assert response.status_code == 503
    assert "detail" in response.json()
