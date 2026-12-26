import json
import logging
from datetime import date, time
from typing import Any

import httpx

from ringo_brain.core_client import CoreClient
from ringo_brain.llm import ToolDefinition

logger = logging.getLogger(__name__)

_DATE_FORMAT = "Date in YYYY-MM-DD format, taken from the upcoming days list in the system prompt."
_TIME_FORMAT = "Time in 24-hour HH:MM format."

LIST_EVENTS = ToolDefinition(
    name="list_events",
    description=(
        "Lists the user's events between two dates, both included. "
        "Use it for questions like 'what do I have this week?' or 'what do I have on Friday?'. "
        "For a single day, use the same date as from_date and to_date."
    ),
    input_schema={
        "type": "object",
        "properties": {
            "from_date": {"type": "string", "description": f"First day of the range. {_DATE_FORMAT}"},
            "to_date": {"type": "string", "description": f"Last day of the range. {_DATE_FORMAT}"},
        },
        "required": ["from_date", "to_date"],
    },
)

SEARCH_EVENTS = ToolDefinition(
    name="search_events",
    description=(
        "Searches the user's events whose title contains a text, ignoring case. "
        "Use it for questions like 'when is my exam?'. Use a short keyword, such as 'examen'."
    ),
    input_schema={
        "type": "object",
        "properties": {
            "text": {"type": "string", "description": "Keyword to look for in event titles."},
        },
        "required": ["text"],
    },
)

CHECK_AVAILABILITY = ToolDefinition(
    name="check_availability",
    description=(
        "Checks whether the user is free during a time slot on a given day. "
        "Returns whether it is available, the timed events that overlap the slot, "
        "and the all-day events of that day (which do not block the slot, but are worth mentioning). "
        "If the user does not say how long the slot is, ask before using this tool."
    ),
    input_schema={
        "type": "object",
        "properties": {
            "date": {"type": "string", "description": _DATE_FORMAT},
            "start_time": {"type": "string", "description": f"Start of the slot. {_TIME_FORMAT}"},
            "end_time": {"type": "string", "description": f"End of the slot. {_TIME_FORMAT}"},
        },
        "required": ["date", "start_time", "end_time"],
    },
)

READ_TOOLS = [LIST_EVENTS, SEARCH_EVENTS, CHECK_AVAILABILITY]


class RingoToolExecutor:
    """Ejecuta las herramientas que pide el modelo para llamar al core"""

    def __init__(self, core_client: CoreClient):
        self._core = core_client

    async def execute(self, name: str, arguments: dict[str, Any]) -> str:
        try:
            result = await self._dispatch(name, arguments)
        except (KeyError, ValueError) as error:
            # Sin argumentos o mal formateados
            return f"Error: invalid arguments for {name}: {error}"
        except httpx.HTTPStatusError as error:
            return f"Error: the agenda rejected the request: {_problem_detail(error.response)}"
        except httpx.HTTPError:
            logger.exception("Could not reach the core while running %s", name)
            return "Error: the agenda is not available right now."

        return json.dumps(result, ensure_ascii=False)

    async def _dispatch(self, name: str, arguments: dict[str, Any]) -> Any:
        match name:
            case "list_events":
                return await self._core.list_events(
                    date.fromisoformat(arguments["from_date"]),
                    date.fromisoformat(arguments["to_date"]),
                )
            case "search_events":
                return await self._core.search_events(arguments["text"])
            case "check_availability":
                return await self._core.check_availability(
                    date.fromisoformat(arguments["date"]),
                    time.fromisoformat(arguments["start_time"]),
                    time.fromisoformat(arguments["end_time"]),
                )
            case _:
                raise ValueError(f"unknown tool {name}")


def _problem_detail(response: httpx.Response) -> str:
    # El core responde con ProblemDetail. Usamos el campo "detail" cuando ocurra un fallo
    try:
        return response.json().get("detail") or response.reason_phrase
    except ValueError:
        return response.reason_phrase