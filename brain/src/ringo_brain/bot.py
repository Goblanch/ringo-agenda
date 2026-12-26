import logging
from datetime import date, datetime, timedelta
from typing import Any

import httpx
from telegram import Update
from telegram.ext import (
    Application,
    CommandHandler,
    ContextTypes,
    MessageHandler,
    filters
)

from ringo_brain.anthropic_llm import AnthropicLLM
from ringo_brain.config import APP_TIMEZONE, Settings
from ringo_brain.core_client import CoreClient
from ringo_brain.history import ConversationHistory
from ringo_brain.llm import LLM, ChatMessage, LLMError
from ringo_brain.prompts import build_system_prompt

logger = logging.getLogger(__name__)

CORE_CLIENT_KEY = "core_client" # Key con la que CoreClient se guarda en bot_data
LLM_KEY = "llm"
HISTORY_KEY = "history" # Key con la que se guarda cada ConversationHistory en bot_data

# Executor temporal hasta que existan las herramientas reales
class _NoToolsExecutor:
    async def execute(self, name: str, arguments: dict[str, Any]) -> str:
        return f"Error: tool {name} is not available yet."

def build_application(settings: Settings) -> Application:
    application = (
        Application.builder()
        .token(settings.telegram_bot_token)
        .post_shutdown(_close_clients)
        .build()
    )

    application.bot_data[CORE_CLIENT_KEY] = CoreClient(settings.core_url)
    application.bot_data[LLM_KEY] = AnthropicLLM(api_key=settings.llm_api_key, model=settings.llm_model)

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
    llm: LLM = context.bot_data[LLM_KEY]
    history = _get_history(context)
    user_text = update.message.text
    now = datetime.now(APP_TIMEZONE)

    messages = history.recent(now) + [ChatMessage(role="user", content=user_text)]

    try:
        reply = await llm.reply(
            system_prompt=build_system_prompt(datetime.now(APP_TIMEZONE)),
            history=messages,
            tools=[],
            executor=_NoToolsExecutor(),
        )
    except LLMError:
        logger.exception("The LLM could not reply")
        await update.message.reply_text("Ahora mismo no puedo pensar: el modelo no responde.")
        return

    logger.info("LLM usage: %d input tokens, %d output tokens", reply.input_tokens, reply.output_tokens)
    history.add_exchange(user_text, reply.text, now)
    await update.message.reply_text(reply.text)

def _get_history(context: ContextTypes.DEFAULT_TYPE) -> ConversationHistory:
    if HISTORY_KEY not in context.chat_data:
        context.chat_data[HISTORY_KEY] = ConversationHistory()
    return context.chat_data[HISTORY_KEY]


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

    llm: LLM = application.bot_data[LLM_KEY]
    await llm.close()