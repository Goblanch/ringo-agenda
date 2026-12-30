import logging
from dataclasses import dataclass
from datetime import date, datetime, time, timedelta
from typing import Any

from aiohttp import web
from telegram import Bot
from telegram.error import TelegramError

from ringo_brain.config import APP_TIMEZONE
from ringo_brain.prompts import describe_date
from ringo_brain.tools import EventFields, describe_event

logger = logging.getLogger(__name__)

# Un recordatorio que llega más tarde que esto se notifica como tarde al usuario
LATE_THRESHOLD = timedelta(minutes=5)

# Keys para guardar objetos en la app aiohttp
_BOT_KEY = web.AppKey("bot", Bot)
_CHAT_ID_KEY = web.AppKey("chat_id", int)

@dataclass(frozen=True)
class Notification:
    """Un recordatorio enviado por el core"""

    reminder_id: int
    fire_at: datetime
    event: EventFields


async def start_notify_server(bot: Bot, chat_id: int, host: str, port: int) -> web.AppRunner:
    """Arranca el servidor HTTP dentro del event loop que está ejecutándose, sin bloquear al bot"""
    app = web.Application()
    app[_BOT_KEY] = bot
    app[_CHAT_ID_KEY] = chat_id
    app.router.add_post("/notify", handle_notify)

    runner = web.AppRunner(app)
    await runner.setup()
    await web.TCPSite(runner, host, port).start()
    logger.info("Notify server listening on %s:%d", host, port)
    return runner    


async def handle_notify(request: web.Request) -> web.Response:
    try:
        notification = _parse_notification(await request.json())
    except (KeyError, TypeError, ValueError) as error:
        return web.json_response({"error": f"invalid notification: {error}"}, status=400)

    text = format_notification(notification, datetime.now(APP_TIMEZONE))
    try:
        await request.app[_BOT_KEY].send_message(chat_id=request.app[_CHAT_ID_KEY], text=text)
    except TelegramError:
        logger.exception("Could not send reminder %d to Telegram", notification.reminder_id)
        # 502: brain funciona pero el servicio detrás suya no
        return web.json_response({"error": "telegram unavailable"}, status=502)

    logger.info("Reminder %d sent", notification.reminder_id)
    return web.json_response({"status": "sent"})


def format_notification(notification: Notification, now: datetime) -> str:
    # e.g. "⏰ Recordatorio: Examen de Estadística · martes 29 de diciembre · 10:00–12:00 · Aula 3.2"
    text = f"⏰ Recordatorio: {describe_event(notification.event)}"

    fire_at = notification.fire_at.astimezone(APP_TIMEZONE)
    if now - fire_at > LATE_THRESHOLD:
        text = f"Te aviso con retraso: tocaba el {describe_date(fire_at)} a las {fire_at:%H:%M}.\n{text}"
    return text


def _parse_notification(data: dict[str, Any]) -> Notification:
    return Notification(
        reminder_id=int(data["reminderId"]),
        fire_at=datetime.fromisoformat(data["fireAt"]),
        event=EventFields(
            title=data["eventTitle"],
            event_date=date.fromisoformat(data["eventDate"]),
            start_time=_optional_time(data.get("startTime")),
            end_time=_optional_time(data.get("endTime")),
            location=data.get("location"),
        ),
    )


def _optional_time(value: str | None) -> time | None:
    return time.fromisoformat(value) if value else None