from pydantic_settings import BaseSettings


class Settings(BaseSettings):
    jwt_secret: str = "test-secret"
    jwt_algorithm: str = "HS256"
    internal_token: str = "test-internal-token"
    billing_service_url: str = "http://billing-service:8081"
    provisioning_service_url: str = "http://provisioning-service:8082"
    llm_provider: str = "google"
    llm_model: str = ""
    llm_api_key: str = ""
    llm_base_url: str = "http://localhost:11434"
    langchain_tracing_v2: bool = False
    langchain_api_key: str = ""
    langchain_project: str = "smart-billing-assistant"
    demo_mode: bool = False

    model_config = {"env_file": ".env", "case_sensitive": False, "extra": "ignore"}


settings = Settings()
