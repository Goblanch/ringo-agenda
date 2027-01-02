from datetime import date, datetime, time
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
        payload = _event_payload(title, event_date, start_time, end_time, location)
        response = await self._client.post("/events", json=payload)
        response.raise_for_status()
        return response.json()

    async def get_event(self, event_id: int) -> dict[str, Any]:
        response = await self._client.get(f"/events/{event_id}")
        response.raise_for_status()
        return response.json()

    async def update_event(
            self,
            event_id: int,
            title: str,
            event_date: date,
            start_time: time | None = None,
            end_time: time | None = None,
            location: str | None = None,
    ) -> dict[str, Any]:
        payload = _event_payload(title, event_date, start_time, end_time, location)
        response = await self._client.put(f"/events/{event_id}", json=payload)
        response.raise_for_status()
        return response.json()

    async def delete_event(self, event_id: int) -> None:
        response = await self._client.delete(f"/events/{event_id}")
        response.raise_for_status()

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

    async def snooze_reminder(
            self,
            reminder_id: int,
            minutes: int | None = None,
            until: datetime | None = None
    ) -> dict[str, Any]:
        payload = {
            "minutes": minutes,
            "until": until.strftime("%Y-%m-%dT%H:%M") if until is not None else None,
        }
        response = await self._client.post(f"/reminders/{reminder_id}/snooze", json=payload)
        response.raise_for_status()
        return response.json()

    # ---------- reminders ---------

    async def list_reminders(self, event_id: int) -> list[dict[str, Any]]:
        response = await self._client.get(f"/events/{event_id}/reminders")
        response.raise_for_status()
        return response.json()

    async def get_reminder(self, reminder_id: int) -> dict[str, Any]:
        response = await self._client.get(f"/reminders/{reminder_id}")
        response.raise_for_status()
        return response.json()

    async def add_reminder(self, event_id, payload: dict[str, Any]) -> dict[str, Any]:
        response = await self._client.post(f"/events/{event_id}/reminders", json=payload)
        response.raise_for_status()
        return response.json()

    async def delete_reminder(self, reminder_id: int) -> None:
        response = await self._client.delete(f"/reminders/{reminder_id}")
        response.raise_for_status()

    async def close(self) -> None:
        await self._client.aclose()


def _event_payload(
    title: str,
    event_date: date,
    start_time: time | None,
    end_time: time | None,
    location: str | None,
) -> dict[str, Any]:
    return {
        "title": title,
        "eventDate": event_date.isoformat(),
        "startTime": _format_time(start_time),
        "endTime": _format_time(end_time),
        "location": location,
    }

def _format_time(value: time | None) -> str | None:
    return value.strftime("%H:%M") if value is not None else None