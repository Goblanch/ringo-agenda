import logging
from dataclasses import dataclass
from datetime import date, datetime, time, timedelta
from typing import Any

from aiohttp import web
from telegram import Bot
from telegram import InlineKeyboardButton, InlineKeyboardMarkup
from telegram.error import TelegramError
from telegram.ext import Application

from ringo_brain.config import APP_TIMEZONE
from ringo_brain.history import get_history
from ringo_brain.prompts import describe_date
from ringo_brain.tools import EventFields, describe_event

logger = logging.getLogger(__name__)

# Un recordatorio que llega más tarde que esto se notifica como tarde al usuario
LATE_THRESHOLD = timedelta(minutes=5)

# Keys para guardar objetos en la app aiohttp
_APPLICATION_KEY = web.AppKey("application", Application)
_CHAT_ID_KEY = web.AppKey("chat_id", int)

SNOOZE_MINUTES = 60

@dataclass(frozen=True)
class Notification:
    """Un recordatorio enviado por el core"""

    reminder_id: int
    event_id: int
    fire_at: datetime
    event: EventFields


async def start_notify_server(application: Application, chat_id: int, host: str, port: int) -> web.AppRunner:
    """Arranca el servidor HTTP dentro del event loop que está ejecutándose, sin bloquear al bot"""
    app = web.Application()
    app[_APPLICATION_KEY] = application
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

    application = request.app[_APPLICATION_KEY]
    chat_id = request.app[_CHAT_ID_KEY]
    now = datetime.now(APP_TIMEZONE)
    text = format_notification(notification, now)

    try:
        await application.bot.send_message(
            chat_id=chat_id,
            text=text,
            reply_markup=_snooze_keyboard(notification.reminder_id),
        )
    except TelegramError:
        logger.exception("Could not send reminder %d to Telegram", notification.reminder_id)
        return web.json_response({"error": "telegram unavailable"}, status=502)

    # El modelo solo ve el historial: con los ids, puede posponer en lenguaje natural
    get_history(application.chat_data[chat_id]).add_exchange(
        "(Aviso automático: Gonzalo no ha escrito nada)",
        f"{text}\n(aviso {notification.reminder_id} del evento {notification.event_id})",
        now,
    )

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
        event_id=int(data["eventId"]),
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


def _snooze_keyboard(reminder_id: int) -> InlineKeyboardMarkup:
    return InlineKeyboardMarkup([[
        InlineKeyboardButton("⏰ En 1 hora", callback_data=f"snooze:{reminder_id}:{SNOOZE_MINUTES}"),
    ]])