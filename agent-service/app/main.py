from fastapi import FastAPI

from app.api.chat import router as chat_router
from app.core.logging import configure_logging

configure_logging()

app = FastAPI(title="Smart Billing Assistant — Agent Service")

app.include_router(chat_router)


@app.get("/health")
async def health() -> dict:
    return {"status": "UP"}
