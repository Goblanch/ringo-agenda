import logging
from datetime import datetime

from telegram import InlineKeyboardButton, InlineKeyboardMarkup, Update
from telegram.ext import (
    Application,
    CallbackQueryHandler,
    ContextTypes,
    MessageHandler,
    filters
)

import httpx

from ringo_brain.anthropic_llm import AnthropicLLM
from ringo_brain.config import APP_TIMEZONE, Settings
from ringo_brain.history import get_history
from ringo_brain.core_client import CoreClient
from ringo_brain.history import ConversationHistory
from ringo_brain.llm import LLM, ChatMessage, LLMError
from ringo_brain.notify_server import start_notify_server
from ringo_brain.pending import PendingAction, clear_pending, get_pending
from ringo_brain.prompts import build_system_prompt
from ringo_brain.tools import ALL_TOOLS, RingoToolExecutor, apply_pending

logger = logging.getLogger(__name__)

CORE_CLIENT_KEY = "core_client" # Key con la que CoreClient se guarda en bot_data
LLM_KEY = "llm"
OWNER_CHAT_ID_KEY = "owner_chat_id" # El chat permitido, para handlers que no pueden usar filtros
NOTIFY_ADDRESS_KEY = "notify_address" # (host, port) del servidor de notify
NOTIFY_RUNNER_KEY = "notify_runner" # El servidor ejecutándose, para pararlo en shutdown


def build_application(settings: Settings) -> Application:
    application = (
        Application.builder()
        .token(settings.telegram_bot_token)
        .post_init(_start_notify_server)
        .post_shutdown(_close_clients)
        .build()
    )

    application.bot_data[CORE_CLIENT_KEY] = CoreClient(settings.core_url)
    application.bot_data[LLM_KEY] = AnthropicLLM(api_key=settings.llm_api_key, model=settings.llm_model)
    application.bot_data[OWNER_CHAT_ID_KEY] = settings.allowed_chat_id
    application.bot_data[NOTIFY_ADDRESS_KEY] = (settings.notify_host, settings.notify_port)

    # RF-04 solo el chat configurado se gestiona, el resto se ignora silecionsamente
    only_owner = filters.Chat(chat_id=settings.allowed_chat_id)

    # only_owner & filters.TEXT & ~filters.COMMAND significa:
    # que venfa de tu chat y que sea texto y que no sea un comando
    application.add_handler(
        MessageHandler(only_owner & filters.TEXT & ~filters.COMMAND, ask_llm)
    )

    # Botones de Sí y No para acciones pendientes
    application.add_handler(CallbackQueryHandler(handle_confirmation, pattern=r"^(confirm|cancel):"))

    # snooze button debajo de cada reminder
    application.add_handler(CallbackQueryHandler(handle_snooze, pattern=r"^snooze:"))

    return application

async def ask_llm(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    llm: LLM = context.bot_data[LLM_KEY]
    core_client: CoreClient = context.bot_data[CORE_CLIENT_KEY]
    history = get_history(context.chat_data)
    user_text = update.message.text
    now = datetime.now(APP_TIMEZONE)

    # Escribir descarta acciones pendientes (design 8.2)
    clear_pending(context.chat_data)

    messages = history.recent(now) + [ChatMessage(role="user", content=user_text)]
    executor = RingoToolExecutor(core_client, context.chat_data, now)

    try:
        reply = await llm.reply(
            system_prompt=build_system_prompt(now),
            history=messages,
            tools=ALL_TOOLS,
            executor=executor,
        )
    except LLMError:
        logger.exception("The LLM could not reply")
        await update.message.reply_text("Ahora mismo no puedo pensar: el modelo no responde.")
        return

    logger.info(
        "LLM usage: %d input, %d cache write, %d cache read, %d output tokens",
        reply.input_tokens, reply.cache_write_tokens, reply.cache_read_tokens, reply.output_tokens,
    )
    history.add_exchange(user_text, reply.text, now)
    await update.message.reply_text(reply.text)

    if executor.new_pending is not None:
        await update.message.reply_text(
            executor.new_pending.summary,
            reply_markup=_confirmation_keyboard(executor.new_pending),
        )


def _confirmation_keyboard(action: PendingAction) -> InlineKeyboardMarkup:
    return InlineKeyboardMarkup([[
        InlineKeyboardButton("✅ Sí", callback_data=f"confirm:{action.id}"),
        InlineKeyboardButton("❌ No", callback_data=f"cancel:{action.id}"),
    ]])

async def handle_confirmation(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    query = update.callback_query
    # Telegram muestra un spinner mientras el bot responde a la query
    await query.answer()

    # CallbackQueryHandler no tiene filtro, hay que comprobar a mano
    if update.effective_chat.id != context.bot_data[OWNER_CHAT_ID_KEY]:
        return

    decision, action_id = query.data.split(":", 1)
    pending = get_pending(context.chat_data)
    now = datetime.now(APP_TIMEZONE)

    # Botones antiguos o acciones expiradas se ignoran
    if pending is None or pending.id != action_id or pending.is_expired(now):
        if pending is not None and pending.id == action_id:
            clear_pending(context.chat_data)
        await query.edit_message_text(f"{query.message.text}\n\nEsto ya no está vigente: pídemelo otra vez.")
        return

    clear_pending(context.chat_data)
    history = get_history(context.chat_data)

    if decision == "cancel":
        await query.edit_message_text(f"{pending.summary}\n\nCancelado.")
        history.add_exchange("(Gonzalo ha pulsado «No»)", "Vale, no lo hago.", now)
        return

    core_client: CoreClient = context.bot_data[CORE_CLIENT_KEY]
    result = await apply_pending(core_client, pending)
    await query.edit_message_text(f"{pending.summary}\n\n{result}")
    history.add_exchange("(Gonzalo ha pulsado «Sí»)", result, now)


async def handle_snooze(update: Update, context: ContextTypes.DEFAULT_TYPE) -> None:
    query = update.callback_query
    await query.answer()

    if update.effective_chat.id != context.bot_data[OWNER_CHAT_ID_KEY]:
        return

    _, reminder_id, minutes = query.data.split(":")
    core_client: CoreClient = context.bot_data[CORE_CLIENT_KEY]
    now = datetime.now(APP_TIMEZONE)

    try:
        snoozed = await core_client.snooze_reminder(int(reminder_id), minutes=int(minutes))
    except httpx.HTTPStatusError:
        result = "No he podido posponerlo: ese aviso no existe."
    except httpx.HTTPError:
        logger.exception("Could not reach the core while snoozing reminder %s", reminder_id)
        result = "No he podido posponerlo: la agenda no responde ahora mismo."
    else:
        fire_at = datetime.fromisoformat(snoozed["fireAt"]).astimezone(APP_TIMEZONE)
        result = f"Pospuesto: te lo vuelvo a recordar a las {fire_at:%H:%M}"

    await query.edit_message_text(f"{query.message.text}\n\n{result}")
    get_history(context.chat_data).add_exchange("(Gonzalo ha pulsado «En 1 hora»)", result, now)


async def _start_notify_server(application: Application) -> None:
    host, port = application.bot_data[NOTIFY_ADDRESS_KEY]
    application.bot_data[NOTIFY_RUNNER_KEY] = await start_notify_server(
        application, application.bot_data[OWNER_CHAT_ID_KEY], host, port
    )


async def _close_clients(application: Application) -> None:
    # Parar de aceptar notificaciones
    runner = application.bot_data.get(NOTIFY_RUNNER_KEY)
    if runner is not None:
        await runner.cleanup()

    core_client: CoreClient = application.bot_data[CORE_CLIENT_KEY]
    await core_client.close()

    llm: LLM = application.bot_data[LLM_KEY]
    await llm.close()