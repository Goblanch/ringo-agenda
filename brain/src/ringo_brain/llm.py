from dataclasses import dataclass
from typing import Any, Literal, Protocol

class LLMError(Exception):
    """Raised cuando el modelo de lenguaje no puede generar una respuesta"""

@dataclass(frozen=True)
class ChatMessage:
    """Un mensaje de la conversación, independiente de cualquier proveedor de LLM."""

    role: Literal["user", "assistant"]
    content: str

@dataclass(frozen=True)
class ToolDefinition:
    """Una herramienta que el modelo puede pedir usar, descrita como un esquema JSON"""

    name: str
    description: str
    input_schema: dict[str, Any]

@dataclass(frozen=True)
class SystemPrompt:
    """Instrucciones del systema separadas de forma que los proveedores puedan cachear la parte que nunca cambia."""

    stable: str # La misma en cada request: personalidad, scope, reglas
    volatile: str # cambia entre requests

@dataclass(frozen=True)
class LLMReply:
    """La respuesta de texto final del modelo y el gasto de tokens generado."""

    text: str
    input_tokens: int # Solo tokens no cacheados
    output_tokens: int
    cache_write_tokens: int = 0
    cache_read_tokens : int = 0

class ToolExecutor(Protocol):
    """Corre las herramientas que pide el modelo. Implementada por la lógica propia de Ringo"""

    async def execute(self, name: str, arguments: dict[str, Any]) -> str: ...

class LLM(Protocol):
    """Un modelo de lenguaje que puede mantener una conversación y usar herramientas."""

    async def reply(
            self,
            system_prompt: SystemPrompt,
            history: list[ChatMessage],
            tools: list[ToolDefinition],
            executor: ToolExecutor,
    ) -> LLMReply: ...

    async def close(self) -> None: ...