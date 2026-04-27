"""Top-level dispatch: take a parsed Intent, do the right thing, return text.

Kept as a plain function for the CLI MVP. When the FastAPI layer (Phase 2)
needs streaming events, this becomes a LangGraph StateGraph; the function
contract here is small enough to swap without touching callers.
"""
from __future__ import annotations
from typing import List

from .intent_router import Intent, route_argv
from .skill_loader import list_skills
from ..logger import setup_logger

logger = setup_logger()


def run_intent(intent: Intent) -> str:
    if intent.kind == "meta":
        return _format_help()
    if intent.kind == "unknown":
        return f"[router] {intent.reason}"
    if intent.kind == "skill":
        from .skill_runner import run_skill_cli, SkillError
        try:
            return run_skill_cli(intent.skill, intent.args or [])
        except SkillError as e:
            return f"[skill error] {e}"
    if intent.kind == "agent":
        from .agent_factory import load_agent
        agent = load_agent(intent.agent)
        return agent.run(intent.task or "")
    return f"[router] unhandled intent kind: {intent.kind!r}"


def run_argv(argv: List[str]) -> str:
    return run_intent(route_argv(argv))


def _format_help() -> str:
    lines = [
        "NOADS — usage:",
        "  /<skill> arg1 arg2 ...    run a skill",
        "  <free text>               run analyst with the text as task",
        "",
        "Available skills:",
    ]
    for s in list_skills():
        lines.append(f"  /{s}")
    return "\n".join(lines)
