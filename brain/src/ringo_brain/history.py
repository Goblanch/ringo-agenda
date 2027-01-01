from collections.abc import MutableMapping
from dataclasses import dataclass
from datetime import datetime, timedelta
from typing import Any

from ringo_brain.llm import ChatMessage

MAX_MESSAGES = 20
MAX_AGE = timedelta(hours=24)
HISTORY_KEY = "history"

@dataclass(frozen=True)
class _Entry:
    message: ChatMessage
    at: datetime

class ConversationHistory:
    """Mensajes recientes de un chat, limitados por número y edad (RF-42)."""

    def __init__(self, max_messages: int = MAX_MESSAGES, max_age: timedelta = MAX_AGE):
        self._entries: list[_Entry] = []
        self._max_messages = max_messages
        self._max_age = max_age

    def add_exchange(self, user_text: str, assistant_text: str, at: datetime) -> None:
        """Almacena un mensaje del usuario y la respuesta de Ringo."""
        self._entries.append(_Entry(ChatMessage(role="user", content=user_text), at))
        self._entries.append(_Entry(ChatMessage(role="assistant", content=assistant_text), at))
        # Eliminamos los mensajes antiguos fuera del límite para que la lista no crezca
        self._entries = self._entries[-self._max_messages:]

    def recent(self, now: datetime) -> list[ChatMessage]:
        """Mensajes para enviar al modelo: dentro del límite y empezando por mensaje de usuario"""
        oldest_allowed = now - self._max_age
        messages = [entry.message for entry in self._entries if entry.at >= oldest_allowed]

        # La API de Anthropoc requiere que la conversación empiece con un mensaje del usuario
        while messages and messages[0].role != "user":
            messages.pop(0)

        return messages


def get_history(chat_data: MutableMapping[Any, Any]) -> ConversationHistory:
    if HISTORY_KEY not in chat_data:
        chat_data[HISTORY_KEY] = ConversationHistory()
    return chat_data[HISTORY_KEY]