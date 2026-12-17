import logging
from datetime import date, timedelta

import httpx
from telegram import Update
from telegram.ext import (
    Application,
    CommandHandler,
    ContextTypes,
    MessageHandler,
    filters
)

from ringo_brain.config import Settings
from ringo_brain.core_client import CoreClient

logger = logging.getLogger(__name__)

CORE_CLIENT_KEY = "core_client" # Key con la que CoreClient se guarda en bot_data

def build_application(settings: Settings) -> Application:
    application = (
        Application.builder()
        .token(settings.telegram_bot_token)
        .post_shutdown(_close_core_client)
        .build()
    )

    application.bot_data[CORE_CLIENT_KEY] = CoreClient(settings.core_url)

    # RF-04 solo el chat configurado se gestiona, el resto se ignora silecionsamente
    only_owner = filters.Chat(chat_id=settings.allowed_chat_id)

    # Comando temporal para probar el brain -> conexión con core
    application.add_handler(CommandHandler("test", create_test_event, filters=only_owner))

    # only_owner & filters.TEXT & ~filters.COMMAND significa:
    # que venfa de tu chat y que sea texto y que no sea un comando
    application.add_handler(
        MessageHandler(only_owner & filters.TEXT & ~filters.COMMAND, echo)
    )

    return application

async def echo(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    text = update.message.text
    logger.info("Received message: %s", text)
    await update.message.reply_text(f"Has dicho: {text}")

# Crea un evento de prueba en el core y responde con el resultado
async def create_test_event(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    core_client: CoreClient = context.bot_data[CORE_CLIENT_KEY]
    tomorrow = date.today() + timedelta(days=1)

    try:
        event = await core_client.create_event(title="Evento de prueba", event_date=tomorrow)
    except httpx.HTTPError:
        logger.exception("Could not create the test event in the core")
        await update.message.reply_text("No he podido crear el evento: el core no responde o ha dado un error.")
        return

    await update.message.reply_text(
        f"Evento creado en el core:\n"
        f"id: {event['id']}\n"
        f"título: {event['title']}\n"
        f"fecha: {event['eventDate']}"
    )

async def _close_core_client(application: Application) -> None:
    core_client: CoreClient = application.bot_data[CORE_CLIENT_KEY]
    await core_client.close()