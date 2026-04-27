"""Event bus + SSE callback handler for streaming skill execution.

The skill runner is fully synchronous and lives inside LangGraph; FastAPI's SSE
endpoint is async. We bridge the two with a per-run `EventBus` that wraps an
`asyncio.Queue`:

  - The SSE handler reads from the queue with `await get()`.
  - The worker thread (running `run_skill`) calls `bus.emit_threadsafe(...)`
    which schedules `queue.put_nowait` on the bus's owning event loop. This is
    the standard pattern for async-queue-from-sync-thread (see asyncio docs).

A bus is bound to a `run_id`; the bus is created by the SSE endpoint, handed to
the runner via `set_current_bus()` (a `ContextVar` so concurrent runs don't
clobber each other), and torn down when the run ends.

Event shape (kept stable for Spring Boot SSE re-broadcast in Phase 3):

  {"type": "<kind>", "run_id": "...", "ts": <ms>, ...kind-specific fields...}

Kinds emitted today:
  run_start | run_end | run_error
  step_start | step_end
  agent_invoke
  tool_call | tool_result | tool_error
  file_write
  hil_request | hil_response
"""
from __future__ import annotations

import asyncio
import contextvars
import json
import os
import time
from typing import Any, Dict, List, Optional
from uuid import UUID

from langchain_core.callbacks import BaseCallbackHandler


# Sentinel pushed into the queue when a run terminates so the SSE generator
# knows it can stop awaiting and close the connection.
_END = object()


def _now_ms() -> int:
    return int(time.time() * 1000)


class EventBus:
    """Per-run event bus. Async consumers, sync (or async) producers.

    The owning event loop is captured at construction; producers running on a
    worker thread use `emit_threadsafe()` which hops back to that loop. The
    same bus instance must not be shared across runs — create a new one per
    `/run` request.
    """

    def __init__(self, run_id: str) -> None:
        self.run_id = run_id
        self._loop = asyncio.get_running_loop()
        self._queue: asyncio.Queue = asyncio.Queue()
        self._closed = False

    # ---- producers --------------------------------------------------------

    # `event_type` (not `kind`) so callers may pass `kind=` as one of `**fields`
    # without clobbering the positional. Steps in particular carry their own
    # `kind` field (invoke_agent / validate_outputs / ...).

    def emit(self, event_type: str, **fields: Any) -> None:
        """Synchronous emit. Safe from the loop thread."""
        if self._closed:
            return
        evt = {"type": event_type, "run_id": self.run_id, "ts": _now_ms(), **fields}
        self._queue.put_nowait(evt)

    def emit_threadsafe(self, event_type: str, **fields: Any) -> None:
        """Emit from a worker thread. Schedules put on the owning loop."""
        if self._closed:
            return
        evt = {"type": event_type, "run_id": self.run_id, "ts": _now_ms(), **fields}
        self._loop.call_soon_threadsafe(self._queue.put_nowait, evt)

    def close_threadsafe(self) -> None:
        """Tell the SSE consumer the run is over. Idempotent."""
        if self._closed:
            return
        self._closed = True
        self._loop.call_soon_threadsafe(self._queue.put_nowait, _END)

    # ---- consumer ---------------------------------------------------------

    async def stream(self):
        """Yield events until close_threadsafe() fires. Use in SSE endpoint."""
        while True:
            item = await self._queue.get()
            if item is _END:
                return
            yield item


# ---- ContextVar plumbing --------------------------------------------------

_current_bus: contextvars.ContextVar[Optional[EventBus]] = contextvars.ContextVar(
    "noads_event_bus", default=None
)


def set_current_bus(bus: Optional[EventBus]) -> contextvars.Token:
    """Bind a bus to the current context. Caller must reset() the token later."""
    return _current_bus.set(bus)


def reset_current_bus(token: contextvars.Token) -> None:
    _current_bus.reset(token)


def get_current_bus() -> Optional[EventBus]:
    return _current_bus.get()


# ---- LangChain callback adapter ------------------------------------------

# Tool kwargs that name a written file. Same list agent_base uses for
# write_scope; mirrored here so file_write events fire before validation runs.
_WRITE_PATH_ARG = {
    "write_file": "file_name",
    "write_document": "file_name",
    "create_document": "file_name",
    "edit_document": "file_name",
}


class SSEEventCallback(BaseCallbackHandler):
    """Translate LangChain tool lifecycle into bus events.

    Designed to coexist with `ToolTraceHandler` — both can be passed to
    `agent.run(callbacks=[...])`. This one only emits SSE events; it does no
    logging of its own.
    """

    def __init__(self, bus: EventBus, agent_name: str) -> None:
        super().__init__()
        self.bus = bus
        self.agent_name = agent_name
        self._call_seq = 0
        # run_id (LangChain's, not ours) -> tool name & file path, set on
        # tool_start so we can correlate file_write on tool_end.
        self._inflight: Dict[UUID, Dict[str, Any]] = {}

    @staticmethod
    def _parse_input(input_str: str) -> Dict[str, Any]:
        if not input_str:
            return {}
        try:
            obj = json.loads(input_str)
            return obj if isinstance(obj, dict) else {}
        except (json.JSONDecodeError, TypeError):
            return {}

    def on_tool_start(
        self,
        serialized: Dict[str, Any],
        input_str: str,
        *,
        run_id: UUID,
        parent_run_id: Optional[UUID] = None,
        tags: Optional[List[str]] = None,
        metadata: Optional[Dict[str, Any]] = None,
        inputs: Optional[Dict[str, Any]] = None,
        **kwargs: Any,
    ) -> None:
        self._call_seq += 1
        name = serialized.get("name") if isinstance(serialized, dict) else None
        name = name or "?"
        args = inputs if isinstance(inputs, dict) else self._parse_input(input_str)
        path_arg = _WRITE_PATH_ARG.get(name)
        target_path = args.get(path_arg) if path_arg else None
        self._inflight[run_id] = {"name": name, "path": target_path}
        # Strip oversized blobs (e.g. execute_code's `code` field) before
        # putting them on the wire. The frontend doesn't need the full body.
        safe_args = {
            k: (v if not (isinstance(v, str) and len(v) > 240) else v[:240] + "…[truncated]")
            for k, v in args.items()
        }
        self.bus.emit_threadsafe(
            "tool_call",
            agent=self.agent_name,
            seq=self._call_seq,
            tool=name,
            args=safe_args,
        )

    def on_tool_end(
        self,
        output: Any,
        *,
        run_id: UUID,
        parent_run_id: Optional[UUID] = None,
        **kwargs: Any,
    ) -> None:
        meta = self._inflight.pop(run_id, {})
        name = meta.get("name", "?")
        text = str(output)
        summary = text[:240] + ("…" if len(text) > 240 else "")
        self.bus.emit_threadsafe(
            "tool_result",
            agent=self.agent_name,
            tool=name,
            summary=summary,
        )
        path = meta.get("path")
        if path and "Error: write_scope violation" not in text:
            # Spring Boot's ArtifactService.recordWrite relativizes this path
            # against session.output_root. Skill tools call write_document with
            # *relative* paths like "analysis/X.md" (CWD == output_root), but
            # Paths.get(rel).toAbsolutePath() on the JVM side anchors against
            # the Spring Boot CWD, not output_root — that mismatch was producing
            # bogus logical_paths and 404s on /artifacts/{id}/content. Resolve
            # against the Python CWD here so the wire value is unambiguously
            # absolute and rooted at output_root.
            abs_path = os.path.abspath(path)
            try:
                exists = os.path.exists(abs_path)
            except OSError:
                exists = False
            self.bus.emit_threadsafe(
                "file_write",
                agent=self.agent_name,
                path=abs_path,
                exists=exists,
            )

    def on_tool_error(
        self,
        error: BaseException,
        *,
        run_id: UUID,
        parent_run_id: Optional[UUID] = None,
        **kwargs: Any,
    ) -> None:
        meta = self._inflight.pop(run_id, {})
        self.bus.emit_threadsafe(
            "tool_error",
            agent=self.agent_name,
            tool=meta.get("name", "?"),
            error=repr(error),
        )
