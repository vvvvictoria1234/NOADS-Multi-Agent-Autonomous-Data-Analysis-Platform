"""Spring Boot-facing run endpoint.

Contract per business-layer §5.3:

    POST /internal/run
    body: {
        run_id,            # SB-generated UUID; mirrors back in every event
        skill_name,        # without leading slash
        skill_args,        # dict (preferred) OR positional list
        data_path,         # absolute path to the dataset on disk
        output_root,       # absolute path; runner chdirs here so relative
                           # writes (analysis/X.md, charts/Y.png, ...) land
                           # inside the per-session output tree
    }
    -> 200 with text/event-stream

    POST /internal/runs/{run_id}/resume   body: {checkpoint_no, answer}
    POST /internal/runs/{run_id}/cancel
    GET  /internal/runs/{run_id}/events    -- SSE reconnect (best-effort)

Why CWD per run instead of plumbing output_root through every skill: the
existing skills + agents write to relative paths like `analysis/X.md`
(plan §6.7 directory contract). Phase 3 keeps that contract intact by
simply chdir-ing once per /internal/run. CWD races between concurrent runs
are serialized by `run_registry.CWD_LOCK` — acceptable for the single-user
MVP. Phase 4 / multi-user can graduate to subprocess isolation.
"""
from __future__ import annotations

import asyncio
import json
import os
import shutil
import threading
from pathlib import Path
from queue import Queue
from typing import Any, Dict, List, Optional, Union

from fastapi import APIRouter, HTTPException
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field

from .events import EventBus, reset_current_bus, set_current_bus
from .run_registry import (
    CWD_LOCK,
    RunControl,
    get as registry_get,
    register as registry_register,
    remove as registry_remove,
    reset_current_run,
    set_current_run,
)
from ..core.skill_loader import list_skills, load_skill
from ..core.skill_runner import SkillError, run_skill
from ..logger import setup_logger

logger = setup_logger()

router = APIRouter(prefix="/internal", tags=["internal"])


class InternalRunRequest(BaseModel):
    run_id: str = Field(..., min_length=8, max_length=64)
    skill_name: str = Field(..., min_length=1, max_length=64)
    # Accept either a dict (preferred — matches business-layer §3.4 skill_args)
    # or a list of positional strings. We coerce internally.
    skill_args: Optional[Union[Dict[str, Any], List[str]]] = None
    data_path: Optional[str] = None
    output_root: str = Field(..., description="Absolute path; will be created if missing.")


class HilAnswerBody(BaseModel):
    checkpoint_no: int
    answer: str = Field(..., max_length=4000)


def _sse_format(event: Dict[str, Any]) -> bytes:
    payload = json.dumps(event, ensure_ascii=False)
    return f"event: {event.get('type', 'message')}\ndata: {payload}\n\n".encode("utf-8")


def _coerce_args(skill_name: str, raw: Optional[Union[Dict[str, Any], List[str]]],
                  data_path: Optional[str]) -> List[str]:
    """Pin the request body's args to the skill's positional argument_hint."""
    skill = load_skill(skill_name)
    hint = list(skill.argument_hint or [])

    if isinstance(raw, list):
        args = [str(x) for x in raw]
    elif isinstance(raw, dict):
        # Pull values in argument_hint order; fall back to data_path for the
        # first slot if the caller didn't pass it.
        args = []
        for h in hint:
            if h in raw:
                args.append(str(raw[h]))
            elif data_path and not args:
                args.append(data_path)
            else:
                break
    else:
        args = []

    if not args and hint and data_path:
        args = [data_path]

    if len(args) < len(hint):
        missing = hint[len(args):]
        raise HTTPException(
            status_code=400,
            detail=f"skill '/{skill_name}' missing argument(s): {missing}; "
                   f"expected order={hint}",
        )
    return args


def _stage_dataset(args: List[str]) -> List[str]:
    """Bridge absolute `data_path` → skill's bare-filename `{dataset}` contract.

    Skills declare `preconditions: data_storage/{dataset}` and expect `{dataset}`
    to be a basename (so output templates like `analysis/quality_{dataset_stem}`
    don't get polluted with path separators / drive letters). /internal/run
    accepts an absolute data_path; here we copy it under
    `<output_root>/data_storage/<basename>` and rewrite arg[0] to the basename.

    Only rewrites when arg[0] looks like an absolute path to an existing file —
    other shapes (already a basename, or a non-path arg) pass through.
    """
    if not args:
        return args
    p = Path(args[0])
    if not p.is_absolute():
        return args
    if not p.is_file():
        # Caller passed an absolute path but it doesn't resolve — surface
        # loudly so we don't silently fall through to a broken skill run.
        logger.warning(
            f"[stage_dataset] arg[0]={args[0]!r} looks absolute but file is missing; "
            f"skill will likely fail with data_storage/ not found"
        )
        return args
    staging_dir = Path("data_storage")
    staging_dir.mkdir(parents=True, exist_ok=True)
    dest = staging_dir / p.name
    if not dest.exists() or dest.stat().st_mtime < p.stat().st_mtime:
        shutil.copy2(p, dest)
    logger.info(
        f"[stage_dataset] staged {p} -> {dest.resolve()}; "
        f"rewriting arg[0] to basename {p.name!r}"
    )
    return [p.name, *args[1:]]


def _worker(rc: RunControl, skill_name: str, args: List[str]) -> str:
    """Synchronous body that runs inside a thread. Holds CWD_LOCK end-to-end.

    The lock serializes runs per Python process. Phase 4 may relax this when
    Spring Boot horizontally scales the engine.
    """
    bus_token = set_current_bus(rc.bus)
    run_token = set_current_run(rc)
    cwd_held = False
    prior_cwd = os.getcwd()
    try:
        CWD_LOCK.acquire()
        cwd_held = True
        rc.output_root.mkdir(parents=True, exist_ok=True)
        os.chdir(str(rc.output_root))
        skill = load_skill(skill_name)
        args = _stage_dataset(args)
        return run_skill(skill, dict(zip(skill.argument_hint, args)))
    finally:
        try:
            os.chdir(prior_cwd)
        except OSError:
            pass
        if cwd_held:
            CWD_LOCK.release()
        reset_current_run(run_token)
        reset_current_bus(bus_token)


@router.post("/run")
async def internal_run(body: InternalRunRequest):
    if body.skill_name not in set(list_skills()):
        raise HTTPException(status_code=404, detail=f"unknown skill '/{body.skill_name}'")

    output_root = Path(body.output_root)
    if not output_root.is_absolute():
        raise HTTPException(status_code=400, detail="output_root must be absolute")
    if body.data_path and not Path(body.data_path).is_absolute():
        raise HTTPException(status_code=400, detail="data_path must be absolute when provided")
    if body.data_path and not Path(body.data_path).exists():
        raise HTTPException(status_code=404, detail=f"data_path not found: {body.data_path}")

    args = _coerce_args(body.skill_name, body.skill_args, body.data_path)

    # Reject duplicate run_ids — Spring Boot generates UUIDs so this should
    # only happen on a misconfigured replay.
    if registry_get(body.run_id) is not None:
        raise HTTPException(status_code=409, detail=f"run_id '{body.run_id}' already active")

    bus = EventBus(body.run_id)
    rc = RunControl(
        run_id=body.run_id,
        bus=bus,
        hil_queue=Queue(),
        cancel_event=threading.Event(),
        output_root=output_root.resolve(),
    )
    registry_register(rc)

    async def event_stream():
        yield _sse_format({
            "type": "run_start",
            "run_id": body.run_id,
            "skill": body.skill_name,
            "args": list(args),
            "output_root": str(rc.output_root),
        })

        loop = asyncio.get_running_loop()
        worker_task = loop.run_in_executor(None, _worker, rc, body.skill_name, args)

        def _finalize(fut: asyncio.Future) -> None:
            try:
                summary = fut.result()
                bus.emit_threadsafe(
                    "run_end", status="ok", summary=(summary or "")[:2000]
                )
            except SkillError as e:
                kind = "cancelled" if rc.is_cancelled() else "skill_error"
                bus.emit_threadsafe("run_error", error=str(e), kind=kind)
                logger.warning(f"[internal_run] run {body.run_id} {kind}: {e}")
            except Exception as e:  # noqa: BLE001
                bus.emit_threadsafe("run_error", error=repr(e), kind="unexpected")
                logger.exception(f"[internal_run] run {body.run_id} crashed")
            finally:
                bus.close_threadsafe()

        worker_task.add_done_callback(_finalize)

        try:
            async for evt in bus.stream():
                yield _sse_format(evt)
        finally:
            registry_remove(body.run_id)
            if not worker_task.done():
                logger.info(
                    f"[internal_run] SSE consumer left; run {body.run_id} still in flight"
                )

    headers = {
        "Cache-Control": "no-cache",
        "X-Accel-Buffering": "no",
        "Connection": "keep-alive",
        "X-NOADS-Run-Id": body.run_id,
    }
    return StreamingResponse(
        event_stream(), media_type="text/event-stream", headers=headers,
    )


@router.post("/runs/{run_id}/resume")
def internal_resume(run_id: str, body: HilAnswerBody) -> Dict[str, Any]:
    rc = registry_get(run_id)
    if rc is None:
        raise HTTPException(status_code=404, detail=f"run '{run_id}' not active")
    rc.hil_queue.put(body.answer or "")
    rc.bus.emit_threadsafe(
        "hil_resume_received",
        checkpoint=body.checkpoint_no,
        answer=body.answer,
    )
    logger.info(f"[internal_run] resume run={run_id} checkpoint={body.checkpoint_no}")
    return {"run_id": run_id, "delivered": True}


@router.post("/runs/{run_id}/cancel")
def internal_cancel(run_id: str) -> Dict[str, Any]:
    rc = registry_get(run_id)
    if rc is None:
        raise HTTPException(status_code=404, detail=f"run '{run_id}' not active")
    rc.cancel_event.set()
    rc.bus.emit_threadsafe("cancel_requested")
    logger.info(f"[internal_run] cancel requested run={run_id}")
    return {"run_id": run_id, "cancelling": True}


@router.get("/runs/{run_id}/status")
def internal_status(run_id: str) -> Dict[str, Any]:
    rc = registry_get(run_id)
    if rc is None:
        return {"run_id": run_id, "active": False}
    return {
        "run_id": run_id,
        "active": True,
        "cancelled": rc.is_cancelled(),
        "output_root": str(rc.output_root),
    }
