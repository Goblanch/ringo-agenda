import logging
from datetime import date, timedelta

import anthropic
import httpx
from anthropic import AsyncAnthropic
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
LLM_CLIENT_KEY = "llm_client" # Clave con la que se guarda el cliente de Anthropic en bot_data
LLM_MODEL_KEY = "llm_model" # Clave con la que se guarda el nombre del modelo en bot_data
MAX_RESPONSE_TOKENS = 1024

def build_application(settings: Settings) -> Application:
    application = (
        Application.builder()
        .token(settings.telegram_bot_token)
        .post_shutdown(_close_clients)
        .build()
    )

    application.bot_data[CORE_CLIENT_KEY] = CoreClient(settings.core_url)
    application.bot_data[LLM_CLIENT_KEY] = AsyncAnthropic(api_key=settings.llm_api_key)
    application.bot_data[LLM_MODEL_KEY] = settings.llm_model

    # RF-04 solo el chat configurado se gestiona, el resto se ignora silecionsamente
    only_owner = filters.Chat(chat_id=settings.allowed_chat_id)

    # Comando temporal para probar el brain -> conexión con core
    application.add_handler(CommandHandler("test", create_test_event, filters=only_owner))

    # only_owner & filters.TEXT & ~filters.COMMAND significa:
    # que venfa de tu chat y que sea texto y que no sea un comando
    application.add_handler(
        MessageHandler(only_owner & filters.TEXT & ~filters.COMMAND, ask_llm)
    )

    return application

async def ask_llm(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    llm_client: AsyncAnthropic = context.bot_data[LLM_CLIENT_KEY]
    model: str = context.bot_data[LLM_MODEL_KEY]
    text = update.message.text

    try:
        response = await llm_client.messages.create(
            model=model,
            max_tokens=MAX_RESPONSE_TOKENS,
            messages=[{"role": "user", "content": text}],
        )
    except anthropic.APIError:
        logger.exception("The LLM request failed")
        await update.message.reply_text("Ahora mismo no puedo pensar: el modelo no responde")
        return

    logger.info(
        "LLM usage: %d input tokens, %d output tokens",
        response.usage.input_tokens,
        response.usage.output_tokens
    )

    # La respuesta es una lista de content blocks. Por el momento solo hay un bloque de texto
    reply = response.content[0].text
    await update.message.reply_text(reply)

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

async def _close_clients(application: Application) -> None:
    core_client: CoreClient = application.bot_data[CORE_CLIENT_KEY]
    await core_client.close()

    llm_client: AsyncAnthropic = application.bot_data[LLM_CLIENT_KEY]
    await llm_client.close()