"""Route a raw user input string to either a skill invocation or a direct agent task.

Routing rules (M4 — keep it boring on purpose):

  /skill arg1 arg2 ...      -> kind="skill"   (positional args resolved by skill_loader)
  /list | /help             -> kind="meta"    (handled by caller)
  <any other text>          -> kind="agent"   (defaults to analyst, free-form task)

Heuristics for free text are intentionally NOT implemented here: the plan calls for a
hard router, not LLM-side intent classification. If you want auto-skill detection,
add it as a separate layer above this one.
"""
from __future__ import annotations

import shlex
from dataclasses import dataclass
from typing import List, Optional

from .skill_loader import list_skills


_DEFAULT_AGENT = "analyst"
_META_COMMANDS = {"list", "help", "skills"}


@dataclass
class Intent:
    kind: str                       # "skill" | "agent" | "meta" | "unknown"
    skill: Optional[str] = None
    args: Optional[List[str]] = None
    agent: Optional[str] = None
    task: Optional[str] = None
    meta: Optional[str] = None       # for kind=="meta": list / help
    reason: Optional[str] = None     # for kind=="unknown": why


def route(text: str) -> Intent:
    """Parse a single user input line. Empty input returns an `unknown` intent."""
    text = (text or "").strip()
    if not text:
        return Intent(kind="unknown", reason="empty input")

    if text.startswith("/"):
        return _route_slash(text)

    return Intent(kind="agent", agent=_DEFAULT_AGENT, task=text)


def route_argv(argv: List[str]) -> Intent:
    """Same as `route`, but the caller has already split argv (saves a re-parse)."""
    if not argv:
        return Intent(kind="unknown", reason="no arguments")
    if argv[0].startswith("/"):
        return _classify_slash(argv[0].lstrip("/").strip(), argv[1:])
    return Intent(kind="agent", agent=_DEFAULT_AGENT, task=" ".join(argv))


def _route_slash(text: str) -> Intent:
    parts = shlex.split(text)
    return _classify_slash(parts[0].lstrip("/").strip(), parts[1:])


def _classify_slash(head: str, args: List[str]) -> Intent:
    if not head or head in _META_COMMANDS:
        return Intent(kind="meta", meta=head or "list")
    available = set(list_skills())
    if head not in available:
        return Intent(
            kind="unknown",
            reason=f"unknown skill '/{head}'. Available: {sorted(available)}",
        )
    return Intent(kind="skill", skill=head, args=args)
