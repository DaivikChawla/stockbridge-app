# Stockbridge API container for Azure App Service (Linux, Central India). See docs/DEPLOY.md.
# Build from backend/:  docker build -t stockbridge-api .   (or `az acr build`, which needs no local Docker)
FROM python:3.12-slim

# uv pinned to the version the team uses, so `uv sync --frozen` resolves the same lock everywhere.
COPY --from=ghcr.io/astral-sh/uv:0.13.7 /uv /bin/uv

# Lightweight OCR binary for in-memory bill-photo fallback when vision screening is unavailable (p83).
RUN apt-get update \
    && apt-get install -y --no-install-recommends tesseract-ocr \
    && rm -rf /var/lib/apt/lists/*

ENV UV_COMPILE_BYTECODE=1 \
    UV_LINK_MODE=copy \
    UV_PYTHON_DOWNLOADS=0 \
    PYTHONUNBUFFERED=1 \
    PYTHONDONTWRITEBYTECODE=1 \
    PORT=8000

WORKDIR /app

# Dependencies first (cached layer), then the code. No dev tools in the image.
COPY pyproject.toml uv.lock .python-version ./
RUN uv sync --frozen --no-dev --no-install-project

# Only what runs: an allow-list, so no local credential file can ride along whatever its name.
COPY alembic.ini ./
COPY app ./app
COPY agent ./agent
COPY planner ./planner
COPY twin ./twin
COPY capture ./capture
COPY speech ./speech
COPY docs_gen ./docs_gen
COPY messaging ./messaging
COPY evals ./evals
COPY migrations ./migrations
RUN uv sync --frozen --no-dev \
    && useradd --create-home --uid 10001 stockbridge \
    && mkdir -p /app/.cache/tts \
    && chown -R stockbridge /app/.cache
USER stockbridge
ENV PATH="/app/.venv/bin:$PATH"

EXPOSE 8000
# App Service runs its own check on /v1/healthz (docs/DEPLOY.md); this one is for `docker run` and other hosts.
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
    CMD python -c "import os,urllib.request; urllib.request.urlopen('http://127.0.0.1:%s/v1/healthz' % os.environ.get('PORT','8000'), timeout=4)" || exit 1

# One worker, on purpose: route locks, the event hub and the agent worker live in this process (ADR-010, scale path in
# docs/ARCHITECTURE.md §13). Scale up the plan, not out. Proxy headers: App Service terminates TLS in front of us.
CMD ["sh", "-c", "exec uvicorn app.main:app --host 0.0.0.0 --port ${PORT} --workers 1 --proxy-headers --forwarded-allow-ips='*' --timeout-keep-alive 75"]
