import secrets
from dataclasses import dataclass
from datetime import datetime, timedelta
from typing import Any

PENDING_ACTION_TTL = timedelta(minutes=10)
_PENDING_ACTION_KEY = "pending_action"

@dataclass(frozen=True)
class PendingAction:
    """Un cambio propuesto por el modelo que espera confirmación del usuario (RF-05)."""

    id: str
    tool: str
    arguments: dict[str, Any]
    summary: str
    created_at: datetime

    def is_expired(self, now: datetime) -> bool:
        return now - self.created_at > PENDING_ACTION_TTL


def new_action_id() -> str:
    # 8 caracteres hexadecimales aleatorios
    return secrets.token_hex(4)

def get_pending(chat_data: dict[Any, Any]) -> PendingAction | None:
    return chat_data.get(_PENDING_ACTION_KEY)

def set_pending(chat_data: dict[Any, Any], action: PendingAction) -> None:
    chat_data[_PENDING_ACTION_KEY] = action

def clear_pending(chat_data: dict[Any, Any]) -> None:
    chat_data.pop(_PENDING_ACTION_KEY, None)