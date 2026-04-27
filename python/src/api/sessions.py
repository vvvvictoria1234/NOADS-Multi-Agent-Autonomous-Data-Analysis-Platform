"""Session CRUD + dataset upload + artifact download.

Routes:
  POST   /api/v1/sessions                        -> create
  GET    /api/v1/sessions                        -> list
  GET    /api/v1/sessions/{id}                   -> read
  POST   /api/v1/sessions/{id}/upload            -> multipart CSV upload
  GET    /api/v1/sessions/{id}/artifacts         -> list known artifacts
  GET    /api/v1/sessions/{id}/artifacts/{path}  -> download one (path-traversal guarded)

The actual `/run` endpoint (SSE) lives in `run.py` so this file stays request/
response only.
"""
from __future__ import annotations

import os
import re
from pathlib import Path
from typing import Any, Dict, List

from fastapi import APIRouter, HTTPException, UploadFile, File
from fastapi.responses import FileResponse

from .sessions_store import STORE, Session
from ..logger import setup_logger

logger = setup_logger()

router = APIRouter(prefix="/api/v1/sessions", tags=["sessions"])


# Project-relative directories that are servable as artifacts. Anything outside
# this allowlist returns 404 even if the file exists. Mirrors the per-agent
# write_scope dirs from plan §6.7 plus data_storage (uploads).
_ARTIFACT_DIRS = (
    "analysis",
    "charts",
    "code",
    "reports",
    "complete_analysis",
    "_raw",
    "data_storage",
)

# Anchor everything to python/ (this file is python/src/api/sessions.py).
_PROJECT_ROOT = Path(__file__).resolve().parents[2]


def _project_path(rel: str) -> Path:
    """Resolve a project-relative path, refusing traversal outside the root."""
    if not rel:
        raise HTTPException(status_code=400, detail="empty path")
    p = (_PROJECT_ROOT / rel).resolve()
    try:
        p.relative_to(_PROJECT_ROOT)
    except ValueError:
        raise HTTPException(status_code=400, detail="path traversal blocked")
    return p


def _safe_filename(name: str) -> str:
    """Strip path components and disallowed characters from upload filenames."""
    base = os.path.basename(name or "").strip()
    base = re.sub(r"[^\w.\-]+", "_", base)
    return base or "uploaded.csv"


def _session_dict(s: Session) -> Dict[str, Any]:
    return {
        "id": s.id,
        "state": s.state,
        "created_at": s.created_at,
        "dataset_path": s.dataset_path,
        "dataset_filename": s.dataset_filename,
        "last_run_id": s.last_run_id,
        "last_skill": s.last_skill,
        "last_args": list(s.last_args),
        "last_summary": s.last_summary,
        "last_error": s.last_error,
        "artifacts": list(s.artifacts),
    }


def _require_session(sid: str) -> Session:
    s = STORE.get(sid)
    if s is None:
        raise HTTPException(status_code=404, detail=f"session '{sid}' not found")
    return s


# ---- CRUD -----------------------------------------------------------------

@router.post("")
def create_session() -> Dict[str, Any]:
    s = STORE.create()
    logger.info(f"[api] session created id={s.id}")
    return _session_dict(s)


@router.get("")
def list_sessions() -> Dict[str, Any]:
    items = [_session_dict(s) for s in STORE.list()]
    return {"count": len(items), "sessions": items}


@router.get("/{sid}")
def get_session(sid: str) -> Dict[str, Any]:
    return _session_dict(_require_session(sid))


# ---- Upload ---------------------------------------------------------------

@router.post("/{sid}/upload")
async def upload_dataset(sid: str, file: UploadFile = File(...)) -> Dict[str, Any]:
    sess = _require_session(sid)

    name = _safe_filename(file.filename or "")
    rel = f"data_storage/{sid}__{name}"
    target = _project_path(rel)
    target.parent.mkdir(parents=True, exist_ok=True)

    # Stream the upload to disk so we don't OOM on big CSVs.
    size = 0
    chunk_size = 1024 * 1024
    with open(target, "wb") as out:
        while True:
            chunk = await file.read(chunk_size)
            if not chunk:
                break
            size += len(chunk)
            out.write(chunk)

    STORE.update(
        sid,
        dataset_path=rel,
        dataset_filename=name,
    )
    logger.info(f"[api] session={sid} uploaded {rel} ({size} bytes)")
    return {
        "session_id": sid,
        "path": rel,
        "filename": name,
        "size_bytes": size,
    }


# ---- Artifacts ------------------------------------------------------------

@router.get("/{sid}/artifacts")
def list_artifacts(sid: str) -> Dict[str, Any]:
    sess = _require_session(sid)
    # The store's list is event-driven; fall back to nothing if no run has
    # happened. (We don't crawl the dirs unconditionally because they're
    # shared across sessions in MVP.)
    return {
        "session_id": sid,
        "count": len(sess.artifacts),
        "artifacts": list(sess.artifacts),
    }


@router.get("/{sid}/artifacts/{path:path}")
def download_artifact(sid: str, path: str):
    _require_session(sid)
    # Constrain to the artifact-dir allowlist before resolving.
    head = path.split("/", 1)[0]
    if head not in _ARTIFACT_DIRS:
        raise HTTPException(
            status_code=404,
            detail=f"artifact root '{head}' not allowed; "
                   f"choose from {list(_ARTIFACT_DIRS)}",
        )
    target = _project_path(path)
    if not target.exists() or not target.is_file():
        raise HTTPException(status_code=404, detail=f"artifact not found: {path}")
    return FileResponse(target, filename=target.name)
