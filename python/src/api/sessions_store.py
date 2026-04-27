"""In-memory session store for the FastAPI MVP (Milestone 6).

A "session" here is the Python-side bookkeeping for a single analysis: which
CSV is uploaded, what state the run is in, what artifacts have appeared. Per
plan §5.4 the canonical Project/Dataset/User identity lives in Spring Boot —
this layer only tracks the work it executes.

In-memory is intentional. The CLI flow doesn't need persistence and Phase 2's
acceptance criterion is "curl smoke-test passes". When Phase 3 lands, Spring
Boot owns durability and Python becomes effectively stateless again.
"""
from __future__ import annotations

import threading
import time
from dataclasses import dataclass, field
from typing import Dict, List, Optional
from uuid import uuid4


# Lifecycle states. Mirror plan §5.5 minus the WAITING_HIL state — Phase 2
# auto-confirms HIL, so RUNNING goes straight to COMPLETED / FAILED.
SESSION_CREATED = "CREATED"
SESSION_RUNNING = "RUNNING"
SESSION_COMPLETED = "COMPLETED"
SESSION_FAILED = "FAILED"


@dataclass
class Session:
    id: str
    created_at: float
    state: str = SESSION_CREATED
    dataset_path: Optional[str] = None       # relative to python/, e.g. data_storage/sample.csv
    dataset_filename: Optional[str] = None   # original upload filename
    last_run_id: Optional[str] = None
    last_skill: Optional[str] = None
    last_args: List[str] = field(default_factory=list)
    last_summary: Optional[str] = None
    last_error: Optional[str] = None
    artifacts: List[str] = field(default_factory=list)  # de-duplicated, append-order

    def add_artifact(self, path: str) -> None:
        if path and path not in self.artifacts:
            self.artifacts.append(path)


class SessionStore:
    def __init__(self) -> None:
        self._sessions: Dict[str, Session] = {}
        self._lock = threading.Lock()

    def create(self) -> Session:
        with self._lock:
            sid = uuid4().hex
            sess = Session(id=sid, created_at=time.time())
            self._sessions[sid] = sess
            return sess

    def get(self, sid: str) -> Optional[Session]:
        with self._lock:
            return self._sessions.get(sid)

    def list(self) -> List[Session]:
        with self._lock:
            return sorted(
                self._sessions.values(), key=lambda s: s.created_at, reverse=True
            )

    def update(self, sid: str, **fields) -> Optional[Session]:
        with self._lock:
            sess = self._sessions.get(sid)
            if sess is None:
                return None
            for k, v in fields.items():
                setattr(sess, k, v)
            return sess


# Process-singleton. FastAPI's `Depends` could inject this, but the MVP has one
# store per process and routes that need it import the singleton directly.
STORE = SessionStore()
