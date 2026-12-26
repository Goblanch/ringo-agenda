from datetime import date, time
from typing import Any

import httpx

DEFAULT_TIMEOUT_SECONDS = 10.0

class CoreClient:
    """Cliente HTTP para la API REST del core"""

    def __init__(self, base_url: str):
        self._client = httpx.AsyncClient(base_url=base_url, timeout=DEFAULT_TIMEOUT_SECONDS)

    async def create_event(
            self,
            title: str,
            event_date: date,
            start_time: time | None = None, # O tipo time o None y por defecto None
            end_time: time | None = None,
            location: str | None = None
    ) -> dict[str, Any]:
        payload = {
            "title": title,
            "eventDate": event_date.isoformat(),
            "startTime": _format_time(start_time),
            "endTime": _format_time(end_time),
            "location": location,
        }
        response = await self._client.post("/events", json=payload)
        response.raise_for_status()
        return response.json()

    async def list_events(self, from_date: date, to_date: date) -> list[dict[str, Any]]:
        response = await self._client.get(
            "/events",
            params={"from": from_date.isoformat(), "to": to_date.isoformat()},
        )
        response.raise_for_status()
        return response.json()

    async def search_events(self, text: str) -> list[dict[str, Any]]:
        response = await self._client.get("/events/search", params={"text": text})
        response.raise_for_status()
        return response.json()

    async def check_availability(self, day: date, start: time, end: time) -> list[dict[str, Any]]:
        response = await self._client.get(
            "/events/availability",
            params={"date": day.isoformat(), "start": _format_time(start), "end": _format_time(end)},
        )
        response.raise_for_status()
        return response.json()

    async def close(self) -> None:
        await self._client.aclose()

def _format_time(value: time | None) -> str | None:
    return value.strftime("%H:%M") if value is not None else None