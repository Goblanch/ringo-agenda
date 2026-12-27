import logging
from typing import Any

import anthropic
from anthropic import AsyncAnthropic

from ringo_brain.llm import ChatMessage, LLMError, LLMReply, ToolDefinition, ToolExecutor

logger = logging.getLogger(__name__)

DEFAULT_MAX_TOKENS = 1024
# Red de seguridad: para si el modelo se mantiene preguntado por herramientas sin contestar
DEFAULT_MAX_TOOL_ROUNDS = 5

class AnthropicLLM:
    """Implementación de LLM de anthropic"""

    def __init__(
            self,
            api_key: str,
            model: str,
            max_tokens: int = DEFAULT_MAX_TOKENS,
            max_tool_rounds: int = DEFAULT_MAX_TOOL_ROUNDS,
    ):
        self._client = AsyncAnthropic(api_key=api_key)
        self._model = model
        self._max_tokens = max_tokens
        self._max_tool_rounds = max_tool_rounds


    async def reply(
        self,
        system_prompt: str,
        history: list[ChatMessage],
        tools: list[ToolDefinition],
        executor: ToolExecutor,
    ) -> LLMReply:
        # Convertir los mensajes al formato de Anthropic
        messages: list[dict[str, Any]] = [
            {"role": message.role, "content": message.content} for message in history
        ]
        request: dict[str, Any] = {"model": self._model, "max_tokens": self._max_tokens}
        if system_prompt:
            request["system"] = system_prompt
        if tools:
            request["tools"] = [_to_anthropic_tool(tool) for tool in tools]

        input_tokens = 0
        output_tokens = 0

        for _ in range(self._max_tool_rounds):
            try:
                response = await self._client.messages.create(messages=messages, **request)
            except anthropic.APIError as error:
                raise LLMError("The Anthropic request failed") from error

            input_tokens += response.usage.input_tokens
            output_tokens += response.usage.output_tokens

            # El modelo contexta con texto: acabó su turno
            if response.stop_reason != "tool_use":
                text = "".join(block.text for block in response.content if block.type == "text")
                return LLMReply(text=text, input_tokens=input_tokens, output_tokens=output_tokens)

            # El modelo pide una o más herramientas: ejecutarlas y mandarlas de vuelta a los resultados
            messages.append({"role": "assistant", "content": response.content})

            tool_results = []
            for block in response.content:
                if block.type == "tool_use":
                    logger.info("Model requested tool %s with %s", block.name, block.input)
                    logger.info("Tool call: %s %s", block.name, block.input)
                    result = await executor.execute(block.name, block.input)
                    tool_results.append(
                        {"type": "tool_result", "tool_use_id": block.id, "content": result}
                    )

            messages.append({"role": "user", "content": tool_results})

        raise LLMError(f"The model asked for tools more than {self._max_tool_rounds} times in a row")

    async def close(self) -> None:
        await self._client.close()


def _to_anthropic_tool(tool: ToolDefinition) -> dict[str, Any]:
    return {
        "name": tool.name,
        "description": tool.description,
        "input_schema": tool.input_schema,
    }