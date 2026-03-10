from contextlib import asynccontextmanager
from collections.abc import AsyncGenerator

import httpx

from app.core.config import settings


@asynccontextmanager
async def internal_http_client() -> AsyncGenerator[httpx.AsyncClient, None]:
    """Yield an httpx AsyncClient pre-configured with the X-Internal-Token header."""
    async with httpx.AsyncClient(
        headers={"X-Internal-Token": settings.internal_token},
        timeout=30.0,
    ) as client:
        yield client
