from typing import Annotated, Any

from langgraph.graph.message import add_messages
from typing_extensions import TypedDict


class AgentState(TypedDict):
    """LangGraph state for a customer session."""

    customer_id: str
    messages: Annotated[list, add_messages]
    # Pre-loaded at session creation (populated in Task 11)
    current_invoice: dict[str, Any] | None
    eligible_plans: list[dict[str, Any]] | None
