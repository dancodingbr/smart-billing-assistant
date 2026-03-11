from langchain_google_genai import ChatGoogleGenerativeAI
from langgraph.checkpoint.memory import MemorySaver
from langgraph.prebuilt import create_react_agent

from app.core.config import settings

# Shared in-process checkpointer — persists conversation history keyed by thread_id
_checkpointer = MemorySaver()


def get_agent(tools: list | None = None, llm=None):
    """Build a ReAct agent graph with the given tools and LLM.

    The shared MemorySaver checkpointer enables multi-turn memory when the
    same thread_id (session_id) is supplied on each invocation.
    """
    if tools is None:
        tools = []
    if llm is None:
        llm = ChatGoogleGenerativeAI(
            model="gemini-2.0-flash",
            google_api_key=settings.google_api_key,
        )
    return create_react_agent(llm, tools, checkpointer=_checkpointer)
