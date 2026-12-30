import os
from dataclasses import dataclass
from dotenv import find_dotenv, load_dotenv
from zoneinfo import ZoneInfo

DEFAULT_CORE_URL = "http://localhost:8080"
DEFAULT_LLM_MODEL = "claude-haiku-5-5"
DEFAULT_NOTIFY_HOST = "127.0.0.1" # Solo esta máquina puede llamar /notify
DEFAULT_NOTIFY_PORT = 8081
APP_TIMEZONE = ZoneInfo("Europe/Madrid")

@dataclass(frozen=True)
class Settings:
    telegram_bot_token : str
    allowed_chat_id : int
    core_url: str
    llm_api_key: str
    llm_model: str
    notify_host : str
    notify_port: int

def load_settings() -> Settings:
    load_dotenv(find_dotenv())

    return Settings(
        telegram_bot_token=_require("TELEGRAM_BOT_TOKEN"),
        allowed_chat_id=_require_int("TELEGRAM_CHAT_ID"),
        core_url=os.environ.get("CORE_URL", DEFAULT_CORE_URL),
        llm_api_key=_require("LLM_API_KEY"),
        llm_model=os.environ.get("LLM_MODEL", DEFAULT_LLM_MODEL),
        notify_host=os.environ.get("NOTIFY_HOST", DEFAULT_NOTIFY_HOST),
        notify_port=os.environ.get("NOTIFY_PORT", DEFAULT_NOTIFY_PORT),
    )

def _require(name: str) -> str:
    value = os.environ.get(name)
    if not value:
        raise RuntimeError(f"Missing required enviroment variable: {name}")
    return value

def _require_int(name: str) -> int:
    value = _require(name)
    try:
        return int(value)
    except ValueError:
        raise RuntimeError(f"Enviroment variable {name} must be an integer, got: {value!r}") from None