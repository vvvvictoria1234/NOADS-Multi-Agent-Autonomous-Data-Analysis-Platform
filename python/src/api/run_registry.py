"""Per-run control plane for /internal/run.

Phase 3 (Spring Boot gateway) drives runs by `run_id` it generated; this
registry threads four primitives through the live skill execution so the
gateway can:

  - stream events                  via `RunControl.bus`
  - resume a HIL pause             via `RunControl.hil_queue.put(answer)`
  - cancel mid-run                 via `RunControl.cancel_event.set()`
  - know where output files land   via `RunControl.output_root`

Skill_runner reads `get_current_run_control()` (a ContextVar) to detect the
new behaviour. Phase 2 paths that don't set one keep auto-confirming HIL.
"""
from __future__ import annotations

import contextvars
import threading
from dataclasses import dataclass
from pathlib import Path
from queue import Queue
from typing import Dict, Optional

from .events import EventBus


@dataclass
class RunControl:
    run_id: str
    bus: EventBus
    hil_queue: "Queue[str]"
    cancel_event: threading.Event
    output_root: Path

    def is_cancelled(self) -> bool:
        return self.cancel_event.is_set()


_REGISTRY: Dict[str, RunControl] = {}
_LOCK = threading.RLock()


def register(rc: RunControl) -> None:
    with _LOCK:
        _REGISTRY[rc.run_id] = rc


def get(run_id: str) -> Optional[RunControl]:
    with _LOCK:
        return _REGISTRY.get(run_id)


def remove(run_id: str) -> None:
    with _LOCK:
        _REGISTRY.pop(run_id, None)


# ---- ContextVar plumbing --------------------------------------------------
# Mirrors events._current_bus so skill_runner can look up the active run
# without a parameter explicitly threaded through every call site.

_current_run: contextvars.ContextVar[Optional[RunControl]] = contextvars.ContextVar(
    "noads_run_control", default=None
)


def set_current_run(rc: Optional[RunControl]) -> contextvars.Token:
    return _current_run.set(rc)


def reset_current_run(token: contextvars.Token) -> None:
    _current_run.reset(token)


def get_current_run_control() -> Optional[RunControl]:
    return _current_run.get()


# Cross-run CWD lock. The skill runner relies on relative paths like
# `analysis/X.md`; switching CWD per /internal/run is the simplest way to
# keep everything writing into the correct session output tree without
# rewriting every skill / agent. Concurrent runs would race on CWD, so we
# serialize at this lock for the MVP. Phase 4 may upgrade to per-run
# subprocess isolation.
CWD_LOCK = threading.RLock()
