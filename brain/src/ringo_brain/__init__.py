from ringo_brain.config import load_settings

def main() -> None:
    settings = load_settings()
    print(f"Core URL: {settings.core_url}")
    print(f"Allowed chat ID: {settings.allowed_chat_id}")
