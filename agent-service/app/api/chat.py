import asyncio

from fastapi import APIRouter, Depends, HTTPException, status
from langchain_core.messages import HumanMessage
from pydantic import BaseModel

from app.agent.graph import get_agent
from app.agent.sessions import session_store
from app.core.config import settings
from app.core.http_client import internal_http_client
from app.core.logging import get_logger
from app.core.security import validate_jwt
from app.tools.billing import make_billing_tools
from app.tools.provisioning import make_provisioning_tools

router = APIRouter(prefix="/chat", tags=["chat"])


class SessionResponse(BaseModel):
    session_id: str


class ChatRequest(BaseModel):
    session_id: str
    message: str


class ChatResponse(BaseModel):
    session_id: str
    response: str


@router.post("/session", response_model=SessionResponse, status_code=status.HTTP_201_CREATED)
async def create_session(customer_id: str = Depends(validate_jwt)) -> SessionResponse:
    """Create a new conversation session and eagerly pre-load invoice and plan context."""
    session_id = session_store.create(customer_id)
    session = session_store._sessions[session_id]
    log = get_logger(customer_id=customer_id, session_id=session_id)
    log.info("session_created")

    # Eager pre-load — failures are non-fatal; tools fall back to on-demand fetching
    try:
        async with internal_http_client() as client:
            invoice_resp, plans_resp = await asyncio.gather(
                client.get(
                    f"{settings.billing_service_url}/api/v1/billing/invoices/current",
                    params={"customerId": customer_id},
                ),
                client.get(
                    f"{settings.provisioning_service_url}/api/v1/provisioning/plans/eligible",
                    params={"customerId": customer_id},
                ),
                return_exceptions=True,
            )
        if not isinstance(invoice_resp, BaseException) and invoice_resp.status_code == 200:
            session.current_invoice = invoice_resp.json()
        if not isinstance(plans_resp, BaseException) and plans_resp.status_code == 200:
            session.eligible_plans = plans_resp.json()
    except Exception:
        pass  # Pre-load failure is non-fatal

    return SessionResponse(session_id=session_id)


@router.post("", response_model=ChatResponse)
async def chat(
    request: ChatRequest,
    customer_id: str = Depends(validate_jwt),
) -> ChatResponse:
    """Send a message and receive a natural-language response from the agent."""
    session = session_store.get(request.session_id)
    if session is None:
        raise HTTPException(
            status_code=status.HTTP_404_NOT_FOUND,
            detail="Session not found or expired",
        )
    if session.customer_id != customer_id:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Session does not belong to this customer",
        )

    log = get_logger(customer_id=customer_id, session_id=request.session_id)
    log.info("chat_request")

    agent = get_agent(
        tools=(
            make_billing_tools(customer_id, preloaded_invoice=session.current_invoice)
            + make_provisioning_tools(customer_id, preloaded_plans=session.eligible_plans)
        )
    )
    config = {"configurable": {"thread_id": request.session_id}}

    try:
        result = await agent.ainvoke(
            {"messages": [HumanMessage(content=request.message)]},
            config=config,
        )
    except Exception as exc:
        log.error("agent_invocation_failed", error=str(exc))
        raise HTTPException(
            status_code=status.HTTP_503_SERVICE_UNAVAILABLE,
            detail="The assistant is temporarily unavailable. Please try again later.",
        ) from exc

    messages = result.get("messages", [])
    last_content = messages[-1].content if messages else "I could not process your request."
    if isinstance(last_content, list):
        response_text = (
            " ".join(block.get("text", "") for block in last_content if isinstance(block, dict))
            or "I could not process your request."
        )
    else:
        response_text = last_content

    return ChatResponse(session_id=request.session_id, response=response_text)
