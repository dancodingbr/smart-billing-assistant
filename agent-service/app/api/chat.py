from fastapi import APIRouter, Depends, HTTPException, status
from langchain_core.messages import HumanMessage
from pydantic import BaseModel

from app.agent.graph import get_agent
from app.agent.sessions import session_store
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
    """Create a new conversation session for the authenticated customer."""
    session_id = session_store.create(customer_id)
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

    agent = get_agent(tools=make_billing_tools(customer_id) + make_provisioning_tools(customer_id))
    config = {"configurable": {"thread_id": request.session_id}}

    result = await agent.ainvoke(
        {"messages": [HumanMessage(content=request.message)]},
        config=config,
    )

    messages = result.get("messages", [])
    last_content = messages[-1].content if messages else "I could not process your request."
    if isinstance(last_content, list):
        response_text = " ".join(
            block.get("text", "") for block in last_content if isinstance(block, dict)
        ) or "I could not process your request."
    else:
        response_text = last_content

    return ChatResponse(session_id=request.session_id, response=response_text)
