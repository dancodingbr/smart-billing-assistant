from langchain_core.language_models import BaseChatModel
from langgraph.checkpoint.memory import MemorySaver
from langgraph.prebuilt import create_react_agent
from pydantic import SecretStr

from app.core.config import settings

# Shared in-process checkpointer — persists conversation history keyed by thread_id
_checkpointer = MemorySaver()

_DEFAULTS: dict[str, str] = {
    "google": "gemini-2.5-flash",
    "anthropic": "claude-opus-4-7",
    "openai": "gpt-4o",
    "ollama": "llama3.2",
}


def build_llm() -> BaseChatModel:
    """Instantiate the configured LLM provider as a LangChain BaseChatModel.

    Reads LLM_PROVIDER and LLM_MODEL from settings. Falls back to per-provider
    defaults when LLM_MODEL is empty.
    """
    provider = settings.llm_provider.lower()
    model = settings.llm_model or _DEFAULTS.get(provider, "")
    if not model:
        raise ValueError(
            f"Unsupported LLM_PROVIDER: {provider!r}. Choose: google, anthropic, openai, ollama"
        )
    if provider == "google":
        from langchain_google_genai import ChatGoogleGenerativeAI

        return ChatGoogleGenerativeAI(model=model, google_api_key=settings.llm_api_key)
    if provider == "anthropic":
        from langchain_anthropic import ChatAnthropic

        return ChatAnthropic(  # type: ignore[call-arg]
            model=model, anthropic_api_key=SecretStr(settings.llm_api_key)
        )
    if provider == "openai":
        from langchain_openai import ChatOpenAI

        return ChatOpenAI(model=model, api_key=SecretStr(settings.llm_api_key))
    if provider == "ollama":
        from langchain_ollama import ChatOllama

        return ChatOllama(model=model, base_url=settings.llm_base_url)
    raise ValueError(
        f"Unsupported LLM_PROVIDER: {provider!r}. Choose: google, anthropic, openai, ollama"
    )


def get_agent(tools: list | None = None, llm: BaseChatModel | None = None):
    """Build a ReAct agent graph with the given tools and LLM.

    The shared MemorySaver checkpointer enables multi-turn memory when the
    same thread_id (session_id) is supplied on each invocation.
    """
    if tools is None:
        tools = []
    if llm is None:
        llm = build_llm()
    return create_react_agent(llm, tools, checkpointer=_checkpointer)
