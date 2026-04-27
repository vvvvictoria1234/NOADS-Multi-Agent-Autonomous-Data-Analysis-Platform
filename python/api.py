"""NOADS FastAPI entry (Phase 2 / Milestone 6).

Run locally:
    cd python/
    uvicorn api:app --reload --host 127.0.0.1 --port 8001

Or directly:
    python api.py

The CLI entry (`main.py`) is unaffected and still works for local invocations.
"""
from __future__ import annotations

import os
import sys

# Same UTF-8 stdout reconfigure as main.py — Windows PowerShell defaults to
# GBK and reports / errors with CJK characters will UnicodeEncodeError on
# uvicorn's access logs otherwise.
for _stream_attr in ("stdout", "stderr"):
    _stream = getattr(sys, _stream_attr, None)
    if _stream and hasattr(_stream, "reconfigure"):
        try:
            _stream.reconfigure(encoding="utf-8", errors="replace")
        except Exception:
            pass

from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware

from src.api import agents as agents_router
from src.api import internal_run as internal_run_router
from src.api import probe as probe_router
from src.api import run as run_router
from src.api import sessions as sessions_router
from src.api import skills as skills_router
from src.logger import setup_logger

logger = setup_logger()


def create_app() -> FastAPI:
    app = FastAPI(
        title="NOADS Agent Engine",
        description="Phase 2 FastAPI wrapper around the NOADS skill runner.",
        version="0.2.0",
    )

    # Phase 3 Spring Boot will sit in front; Phase 4 Vue will hit it directly
    # in dev. Allow the configured origins (defaults to permissive for dev).
    raw_origins = os.getenv("NOADS_CORS_ORIGINS", "*")
    origins = [o.strip() for o in raw_origins.split(",") if o.strip()]
    app.add_middleware(
        CORSMiddleware,
        allow_origins=origins,
        allow_credentials=True,
        allow_methods=["*"],
        allow_headers=["*"],
    )

    app.include_router(agents_router.router)
    app.include_router(skills_router.router)
    app.include_router(sessions_router.router)
    app.include_router(run_router.router)
    app.include_router(probe_router.router)
    app.include_router(internal_run_router.router)

    @app.get("/health")
    def health() -> dict:
        return {
            "status": "ok",
            "qwen_key_set": bool(os.getenv("DASHSCOPE_API_KEY")),
        }

    @app.get("/")
    def root() -> dict:
        return {
            "name": "NOADS Agent Engine",
            "version": "0.2.0",
            "docs": "/docs",
            "endpoints": {
                "health": "/health",
                "agents": "/api/v1/agents",
                "skills": "/api/v1/skills",
                "sessions": "/api/v1/sessions",
            },
        }

    logger.info("[api] NOADS FastAPI app constructed; CORS=%s", origins)
    return app


app = create_app()


if __name__ == "__main__":
    import uvicorn

    host = os.getenv("NOADS_HOST", "127.0.0.1")
    port = int(os.getenv("NOADS_PORT", "8001"))
    uvicorn.run("api:app", host=host, port=port, reload=False)
