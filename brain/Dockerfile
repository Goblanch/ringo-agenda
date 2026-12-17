# Imagen oficial de uv con python 3.13 preinstalado (Debian slim de base)
FROM ghcr.io/astral-sh/uv:python3.13-bookworm-slim

WORKDIR /app

# Compilar .py a bytecode en tiempo de instalación, copiar packages en vez de linking,
# e imprimir los logs inmediatamente en vez de hacer buffering
ENV UV_COMPILE_BYTECODE=1 \
    UV_LINK_MODE=copy \
    PYTHONUNBUFFERED=1

# Instalar solo las dependencias primero para cachearlas
COPY pyproject.toml uv.lock ./
RUN uv sync --frozen --no-install-project --no-dev

# Copiar el código fuente e instalar el proyecto
COPY src/ src/
RUN uv sync --frozen --no-dev

# Usar el entorno virtual del proyecto directamente
ENV PATH="/app/.venv/bin:$PATH"

CMD ["ringo-brain"]