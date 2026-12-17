import logging

from telegram import Update
from telegram.ext import Application, ContextTypes, MessageHandler, filters

from ringo_brain.config import Settings

logger = logging.getLogger(__name__)

def build_application(settings: Settings) -> Application:
    application = Application.builder().token(settings.telegram_bot_token).build()

    # RF-04 solo el chat configurado se gestiona, el resto se ignora silecionsamente
    only_owner = filters.Chat(chat_id=settings.allowed_chat_id)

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