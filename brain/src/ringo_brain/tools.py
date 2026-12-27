import json
import logging
from dataclasses import dataclass
from datetime import date, datetime, time
from typing import Any

import httpx

from ringo_brain.core_client import CoreClient
from ringo_brain.llm import ToolDefinition
from ringo_brain.pending import PendingAction, new_action_id, set_pending
from ringo_brain.prompts import describe_date

logger = logging.getLogger(__name__)

_DATE_FORMAT = "Date in YYYY-MM-DD format, taken from the upcoming days list in the system prompt."
_TIME_FORMAT = "Time in 24-hour HH:MM format."

# ---------- Read tools: se ejecutan directamente ----------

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

# ---------- Write tools: necesitan confirmación de usuario ----------

_EVENT_FIELDS: dict[str, Any] = {
    "title": {"type": "string", "description": "Short event title, e.g. 'Examen de Estadística'."},
    "event_date": {"type": "string", "description": _DATE_FORMAT},
    "start_time": {
        "type": ["string", "null"],
        "description": f"Start time. {_TIME_FORMAT} Null or omitted for an all-day event.",
    },
    "end_time": {
        "type": ["string", "null"],
        "description": f"End time. {_TIME_FORMAT} Only when start_time is set, and later than it.",
    },
    "location": {"type": ["string", "null"], "description": "Where it takes place, only if the user says it."},
}

_EVENT_ID = {"type": "integer", "description": "Id of the event, found with list_events or search_events."}

CREATE_EVENT = ToolDefinition(
    name="create_event",
    description=(
        "Proposes creating a new event. It is NOT created yet: the user must confirm it with a button."
    ),
    input_schema={"type": "object", "properties": _EVENT_FIELDS, "required": ["title", "event_date"]},
)

UPDATE_EVENT = ToolDefinition(
    name="update_event",
    description=(
        "Proposes changing an existing event. Send only the fields that change; the rest keep their value. "
        "To turn it into an all-day event, send start_time and end_time as null. "
        "It is NOT changed yet: the user must confirm it with a button."
    ),
    input_schema={
        "type": "object",
        "properties": {"event_id": _EVENT_ID, **_EVENT_FIELDS},
        "required": ["event_id"],
    },
)

DELETE_EVENT = ToolDefinition(
    name="delete_event",
    description="Proposes deleting an event. It is NOT deleted yet: the user must confirm it with a button.",
    input_schema={"type": "object", "properties": {"event_id": _EVENT_ID}, "required": ["event_id"]},
)

WRITE_TOOLS = [CREATE_EVENT, UPDATE_EVENT, DELETE_EVENT]
ALL_TOOLS = READ_TOOLS + WRITE_TOOLS
_WRITE_TOOL_NAMES = {tool.name for tool in WRITE_TOOLS}


@dataclass(frozen=True)
class EventFields:
    title: str
    event_date: date
    start_time: time | None
    end_time: time | None
    location: str | None


class RingoToolExecutor:
    """Ejecuta las herramientas que pide el modelo para llamar al core"""

    def __init__(self, core_client: CoreClient, chat_data: dict[Any, Any], now: datetime):
        self._core = core_client
        self._chat_data = chat_data
        self._now = now
        self.new_pending: PendingAction | None = None

    async def execute(self, name: str, arguments: dict[str, Any]) -> str:
        try:
            if name in _WRITE_TOOL_NAMES:
                return await self._propose(name, arguments)
            result = await self._dispatch_read(name, arguments)
        except (KeyError, ValueError) as error:
            # Sin argumentos o mal formateados
            return f"Error: invalid arguments for {name}: {error}"
        except httpx.HTTPStatusError as error:
            return f"Error: the agenda rejected the request: {_problem_detail(error.response)}"
        except httpx.HTTPError:
            logger.exception("Could not reach the core while running %s", name)
            return "Error: the agenda is not available right now."

        return json.dumps(result, ensure_ascii=False)

    async def _dispatch_read(self, name: str, arguments: dict[str, Any]) -> Any:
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

    async def _propose(self, name: str, arguments: dict[str, Any]) -> str:
        if self.new_pending is not None:
            return(
                "Error: only one change can be confirmed at a time. "
                "Ask the user to confirm the change already proposed, then propose the next one."
            )

        summary = await self._summarize(name, arguments)
        action = PendingAction(
            id = new_action_id(),
            tool = name,
            arguments=arguments,
            summary=summary,
            created_at=self._now,
        )
        set_pending(self._chat_data, action)
        self.new_pending = action

        return (
            f'Pending confirmation. The user now sees this summary with Yes and No buttons: "{summary}". '
            "Tell them in one short sentence to confirm with the buttons. Do not say it is done."
        )

    async def _summarize(self, name: str, arguments: dict[str, Any]) -> str:
        match name:
            case "create_event":
                return f"Voy a crear: {describe_event(_apply_arguments(arguments))}"
            case "update_event":
                current = _fields_from_core(await self._core.get_event(arguments["event_id"]))
                updated = _apply_arguments(arguments, base=current)
                return f"Voy a cambiar: {describe_event(current)} → {describe_event(updated)}"
            case "delete_event":
                current = _fields_from_core(await self._core.get_event(arguments["event_id"]))
                return f"Voy a borrar: {describe_event(current)}"
            case _:
                raise ValueError(f"unknown tool {name}")

async def apply_pending(core: CoreClient, action: PendingAction) -> str:
    arguments = action.arguments
    try:
        match action.tool:
            case "create_event":
                fields = _apply_arguments(arguments)
                await core.create_event(
                    fields.title, fields.event_date, fields.start_time, fields.end_time, fields.location
                )
                return f"Hecho, apuntado: {describe_event(fields)}"
            case "update_event":
                current = _fields_from_core(await core.get_event(arguments["event_id"]))
                fields = _apply_arguments(arguments, base=current)
                await core.update_event(
                    arguments["event_id"],
                    fields.title, fields.event_date, fields.start_time, fields.end_time, fields.location
                )
                return f"Hecho, cambiado: {describe_event(fields)}"
            case "delete_event":
                current = _fields_from_core(await core.get_event(arguments["event_id"]))
                await core.delete_event(arguments["event_id"])
                return f"Hecho, borrado: {describe_event(current)}"
            case _:
                return "No he podido hacerlo: acción desconocida."
    except httpx.HTTPStatusError as error:
        return f"No he podido hacerlo: {_problem_detail(error.response)}"
    except httpx.HTTPError:
        logger.exception("Could not reach the core while applying %s", action.tool)
        return "No he podido hacerlo: la agenda no responde ahora mismo."

def describe_event(fields: EventFields) -> str:
    parts = [fields.title, describe_date(fields.event_date)]
    if fields.start_time is None:
        parts.append("todo el día")
    elif fields.end_time is None:
        parts.append(f"{fields.start_time:%H:%M}")
    else:
        parts.append(f"{fields.start_time:%H:%M}–{fields.end_time:%H:%M}")
    if fields.location:
        parts.append(fields.location)
    return " · ".join(parts)

def _fields_from_core(event: dict[str, Any]) -> EventFields:
    return EventFields(
        title=event["title"],
        event_date=date.fromisoformat(event["eventDate"]),
        start_time=_parse_time(event.get("startTime")),
        end_time=_parse_time(event.get("endTime")),
        location=event.get("location"),
    )

def _apply_arguments(arguments: dict[str, Any], base: EventFields | None = None) -> EventFields:
    def pick(key: str, current: Any) -> Any:
        return arguments[key] if key in arguments else current

    fields = EventFields(
        title=pick("title", base.title if base else None),
        event_date=_parse_date(pick("event_date", base.event_date if base else None)),
        start_time=_parse_time(pick("start_time", base.start_time if base else None)),
        end_time=_parse_time(pick("end_time", base.end_time if base else None)),
        location=pick("location", base.location if base else None),
    )

    if not fields.title or fields.event_date is None:
        raise ValueError("title and event_date are required")
    if fields.end_time is not None and fields.start_time is None:
        raise ValueError("end_time requires start_time")
    if fields.start_time and fields.end_time and fields.end_time <= fields.start_time:
        raise ValueError("end_time must be later than start_time")
    return fields

def _parse_date(value: date | str | None) -> date | None:
    return date.fromisoformat(value) if isinstance(value, str) else value

def _parse_time(value: time | str | None) -> time | None:
    return time.fromisoformat(value) if isinstance(value, str) else value


def _problem_detail(response: httpx.Response) -> str:
    # El core responde con ProblemDetail. Usamos el campo "detail" cuando ocurra un fallo
    try:
        return response.json().get("detail") or response.reason_phrase
    except ValueError:
        return response.reason_phrase