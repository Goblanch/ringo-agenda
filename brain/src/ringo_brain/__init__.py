import logging

from ringo_brain.bot import build_application
from ringo_brain.config import load_settings

def main() -> None:
    logging.basicConfig(
        format="%(asctime)s %(levelname)s %(name)s: %(message)s",
        level=logging.INFO
    )
    # httpx loggea cada polling request al nivel INFO. Mantenemos solo los warning
    logging.getLogger("httpx").setLevel(logging.WARNING)
    logging.getLogger("httpx2").setLevel(logging.WARNING)

    settings = load_settings()
    application = build_application(settings)
    application.run_polling()
