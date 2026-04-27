"""POST /api/v1/sessions/{id}/run — execute a skill, stream events via SSE.

Mechanics:
  1. Resolve session + skill + args (default args fall back to session dataset).
  2. Build a fresh EventBus bound to the request's running loop.
  3. Run `run_skill` in a thread pool executor. The executor function attaches
     the bus to a ContextVar so `skill_runner` can call `get_current_bus()`
     transparently — no new parameters threaded through the runner.
  4. Concurrently consume `bus.stream()` and yield `data: <json>\\n\\n` lines.
  5. When the worker future resolves, emit `run_end` (or `run_error`) and
     close the bus so the generator drains and the SSE response completes.
"""
from __future__ import annotations

import asyncio
import json
import os
from typing import Any, Dict, List, Optional
from uuid import uuid4

from fastapi import APIRouter, HTTPException
from fastapi.responses import StreamingResponse
from pydantic import BaseModel, Field

from .events import EventBus, reset_current_bus, set_current_bus
from .sessions_store import (
    SESSION_COMPLETED,
    SESSION_FAILED,
    SESSION_RUNNING,
    STORE,
)
from ..core.skill_loader import list_skills, load_skill
from ..core.skill_runner import SkillError, run_skill
from ..logger import setup_logger

logger = setup_logger()

router = APIRouter(prefix="/api/v1/sessions", tags=["run"])


class RunRequest(BaseModel):
    skill: str = Field(..., description="Skill name without the leading `/`.")
    args: Optional[List[str]] = Field(
        default=None,
        description="Positional skill arguments. If omitted, the session's "
                    "uploaded dataset path is used as the first argument.",
    )


def _sse_format(event: Dict[str, Any]) -> bytes:
    """Encode a dict event as a single SSE message frame."""
    payload = json.dumps(event, ensure_ascii=False)
    # `event:` line lets clients route by type without parsing JSON. `data:`
    # carries the full body. Trailing blank line terminates the SSE frame.
    return f"event: {event.get('type', 'message')}\ndata: {payload}\n\n".encode("utf-8")


def _resolve_args(skill_name: str, body_args: Optional[List[str]], dataset_path: Optional[str]) -> List[str]:
    skill = load_skill(skill_name)
    args = list(body_args) if body_args else []
    if not args and skill.argument_hint and dataset_path:
        # Plug the dataset in as the first positional arg. Most skills' first
        # hint is `dataset` / `csv_path`; if a skill needs more than one arg,
        # the caller has to pass them explicitly.
        args = [dataset_path]
    if len(args) < len(skill.argument_hint):
        missing = skill.argument_hint[len(args):]
        raise HTTPException(
            status_code=400,
            detail=f"skill '/{skill_name}' missing argument(s): {missing}; "
                   f"expected order={skill.argument_hint}",
        )
    return args


def _worker(bus: EventBus, skill_name: str, args: List[str]) -> str:
    """Sync entry point for the executor. Bind the bus, run the skill, return summary."""
    token = set_current_bus(bus)
    try:
        skill = load_skill(skill_name)
        return run_skill(skill, dict(zip(skill.argument_hint, args)))
    finally:
        reset_current_bus(token)


@router.post("/{sid}/run")
async def run_skill_sse(sid: str, body: RunRequest):
    sess = STORE.get(sid)
    if sess is None:
        raise HTTPException(status_code=404, detail=f"session '{sid}' not found")

    if body.skill not in set(list_skills()):
        raise HTTPException(status_code=404, detail=f"unknown skill '/{body.skill}'")

    args = _resolve_args(body.skill, body.args, sess.dataset_path)

    run_id = uuid4().hex
    STORE.update(
        sid,
        state=SESSION_RUNNING,
        last_run_id=run_id,
        last_skill=body.skill,
        last_args=list(args),
        last_summary=None,
        last_error=None,
    )

    async def event_stream():
        bus = EventBus(run_id)
        # Tell the client what to expect before any worker output.
        yield _sse_format({
            "type": "run_start",
            "run_id": run_id,
            "session_id": sid,
            "skill": body.skill,
            "args": list(args),
        })

        loop = asyncio.get_running_loop()
        # Run the synchronous skill_runner on a worker thread; events flow
        # back through `bus.emit_threadsafe` inside skill_runner.
        worker_task = loop.run_in_executor(None, _worker, bus, body.skill, args)

        # When the worker resolves, emit a terminal run_end / run_error and
        # close the bus so the consumer below stops awaiting.
        def _finalize(fut: asyncio.Future) -> None:
            try:
                summary = fut.result()
                bus.emit_threadsafe(
                    "run_end", status="ok", summary=(summary or "")[:2000],
                )
                STORE.update(sid, state=SESSION_COMPLETED, last_summary=summary)
            except SkillError as e:
                bus.emit_threadsafe("run_error", error=str(e), kind="skill_error")
                STORE.update(sid, state=SESSION_FAILED, last_error=str(e))
                logger.warning(f"[api] run {run_id} skill_error: {e}")
            except Exception as e:  # noqa: BLE001 — surface anything to the client
                bus.emit_threadsafe(
                    "run_error", error=repr(e), kind="unexpected"
                )
                STORE.update(sid, state=SESSION_FAILED, last_error=repr(e))
                logger.exception(f"[api] run {run_id} crashed")
            finally:
                bus.close_threadsafe()

        worker_task.add_done_callback(_finalize)

        try:
            async for evt in bus.stream():
                # Tee file_write events into the session's artifact list
                # before forwarding to the client.
                if evt.get("type") == "file_write":
                    path = evt.get("path")
                    if path:
                        s = STORE.get(sid)
                        if s is not None:
                            s.add_artifact(path)
                yield _sse_format(evt)
        finally:
            # If the client disconnects mid-run, the worker keeps going (a
            # synchronous LangGraph call is uninterruptible) but we mark the
            # session so the caller can poll for the final state.
            if not worker_task.done():
                logger.info(f"[api] SSE consumer exited; run {run_id} still in flight")

    headers = {
        "Cache-Control": "no-cache",
        "X-Accel-Buffering": "no",  # nginx: don't buffer the stream
        "Connection": "keep-alive",
    }
    return StreamingResponse(
        event_stream(), media_type="text/event-stream", headers=headers,
    )
