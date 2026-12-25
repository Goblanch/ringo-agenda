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
class LLMReply:
    """La respuesta de texto final del modelo y el gasto de tokens generado."""

    text: str
    input_tokens: int
    output_tokens: int

class ToolExecutor(Protocol):
    """Corre las herramientas que pide el modelo. Implementada por la lógica propia de Ringo"""

    async def execute(self, name: str, arguments: dict[str, Any]) -> str: ...

class LLM(Protocol):
    """Un modelo de lenguaje que puede mantener una conversación y usar herramientas."""

    async def reply(
            self,
            system_prompt: str,
            history: list[ChatMessage],
            tools: list[ToolDefinition],
            executor: ToolExecutor,
    ) -> LLMReply: ...

    async def close(self) -> None: ...