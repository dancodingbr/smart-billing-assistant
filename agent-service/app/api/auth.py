"""Demo token endpoint (US-07) — issues a short-lived JWT for browser demos.

Active only when DEMO_MODE=true. Not intended for production use.
"""

from datetime import datetime, timedelta, timezone

from fastapi import APIRouter, HTTPException, status
from jose import jwt
from pydantic import BaseModel

from app.core.config import settings

router = APIRouter(prefix="/auth", tags=["auth"])

_TOKEN_EXPIRY_HOURS = 1


class DemoTokenRequest(BaseModel):
    customer_id: str


class DemoTokenResponse(BaseModel):
    access_token: str
    token_type: str = "bearer"


@router.post("/demo-token", response_model=DemoTokenResponse)
def issue_demo_token(request: DemoTokenRequest) -> DemoTokenResponse:
    """Issue a demo JWT for a given customer_id.

    Returns 403 when DEMO_MODE is disabled; 400 when customer_id is empty.
    """
    if not settings.demo_mode:
        raise HTTPException(
            status_code=status.HTTP_403_FORBIDDEN,
            detail="Demo mode is disabled.",
        )
    if not request.customer_id.strip():
        raise HTTPException(
            status_code=status.HTTP_400_BAD_REQUEST,
            detail="customer_id must not be empty.",
        )
    expiry = datetime.now(tz=timezone.utc) + timedelta(hours=_TOKEN_EXPIRY_HOURS)
    payload = {"customer_id": request.customer_id, "exp": expiry}
    token = jwt.encode(payload, settings.jwt_secret, algorithm=settings.jwt_algorithm)
    return DemoTokenResponse(access_token=token)
