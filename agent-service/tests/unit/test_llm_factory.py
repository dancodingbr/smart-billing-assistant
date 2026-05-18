"""Unit tests for build_llm() provider factory (TDD Red phase).

Each test patches settings to simulate a specific LLM_PROVIDER value, then
asserts the correct LangChain class is instantiated with the right arguments.
"""

from unittest.mock import MagicMock, patch

import pytest


def _make_settings(
    provider: str,
    model: str = "",
    api_key: str = "test-key",
    base_url: str = "http://localhost:11434",
) -> MagicMock:
    s = MagicMock()
    s.llm_provider = provider
    s.llm_model = model
    s.llm_api_key = api_key
    s.llm_base_url = base_url
    return s


def test_build_llm_google_uses_default_model() -> None:
    """google provider: instantiates ChatGoogleGenerativeAI with the default model."""
    mock_settings = _make_settings("google")
    with (
        patch("app.agent.graph.settings", mock_settings),
        patch("langchain_google_genai.ChatGoogleGenerativeAI") as MockClass,
    ):
        from app.agent.graph import build_llm

        build_llm()
        MockClass.assert_called_once_with(model="gemini-2.5-flash", google_api_key="test-key")


def test_build_llm_anthropic_uses_custom_model() -> None:
    """anthropic provider: respects an explicit llm_model override."""
    mock_settings = _make_settings("anthropic", model="claude-haiku-4-5")
    with (
        patch("app.agent.graph.settings", mock_settings),
        patch("langchain_anthropic.ChatAnthropic") as MockClass,
    ):
        from app.agent.graph import build_llm

        build_llm()
        from pydantic import SecretStr

        MockClass.assert_called_once_with(
            model="claude-haiku-4-5", anthropic_api_key=SecretStr("test-key")
        )


def test_build_llm_openai_uses_default_model() -> None:
    """openai provider: instantiates ChatOpenAI with the default model."""
    mock_settings = _make_settings("openai")
    with (
        patch("app.agent.graph.settings", mock_settings),
        patch("langchain_openai.ChatOpenAI") as MockClass,
    ):
        from app.agent.graph import build_llm

        build_llm()
        from pydantic import SecretStr

        MockClass.assert_called_once_with(model="gpt-4o", api_key=SecretStr("test-key"))


def test_build_llm_ollama_uses_base_url_not_api_key() -> None:
    """ollama provider: instantiates ChatOllama with base_url; no api_key passed."""
    mock_settings = _make_settings("ollama", base_url="http://myhost:11434")
    with (
        patch("app.agent.graph.settings", mock_settings),
        patch("langchain_ollama.ChatOllama") as MockClass,
    ):
        from app.agent.graph import build_llm

        build_llm()
        call_kwargs = MockClass.call_args.kwargs
        assert call_kwargs["model"] == "llama3.2"
        assert call_kwargs["base_url"] == "http://myhost:11434"
        assert "api_key" not in call_kwargs


def test_build_llm_unknown_provider_raises_value_error() -> None:
    """Unknown LLM_PROVIDER must raise ValueError with a helpful message."""
    mock_settings = _make_settings("notareal")
    with patch("app.agent.graph.settings", mock_settings):
        from app.agent.graph import build_llm

        with pytest.raises(ValueError, match="Unsupported LLM_PROVIDER"):
            build_llm()
