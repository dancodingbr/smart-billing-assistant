import uuid
from datetime import datetime, timedelta, timezone

SESSION_TTL = timedelta(minutes=30)


class Session:
    def __init__(self, session_id: str, customer_id: str) -> None:
        self.session_id = session_id
        self.customer_id = customer_id
        self.last_active: datetime = datetime.now(timezone.utc)
        self.current_invoice: dict | None = None
        self.eligible_plans: dict | None = None

    def is_expired(self) -> bool:
        return datetime.now(timezone.utc) - self.last_active > SESSION_TTL

    def touch(self) -> None:
        self.last_active = datetime.now(timezone.utc)


class SessionStore:
    """In-process session registry with lazy TTL eviction."""

    def __init__(self) -> None:
        self._sessions: dict[str, Session] = {}

    def create(self, customer_id: str) -> str:
        session_id = str(uuid.uuid4())
        self._sessions[session_id] = Session(session_id, customer_id)
        return session_id

    def get(self, session_id: str) -> Session | None:
        session = self._sessions.get(session_id)
        if session is None:
            return None
        if session.is_expired():
            del self._sessions[session_id]
            return None
        session.touch()
        return session

    def evict_expired(self) -> int:
        """Remove all expired sessions; returns the count evicted."""
        expired = [sid for sid, s in self._sessions.items() if s.is_expired()]
        for sid in expired:
            del self._sessions[sid]
        return len(expired)


# Singleton store — shared across the FastAPI process
session_store = SessionStore()
