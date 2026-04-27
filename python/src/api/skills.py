"""GET /api/v1/skills — list registered skills and their frontmatter."""
from __future__ import annotations

from typing import Any, Dict

from fastapi import APIRouter, HTTPException

from ..core.skill_loader import list_skills, load_skill
from ..logger import setup_logger

logger = setup_logger()

router = APIRouter(prefix="/api/v1/skills", tags=["skills"])


def _skill_summary(name: str) -> Dict[str, Any]:
    try:
        s = load_skill(name)
    except (FileNotFoundError, ValueError) as e:
        logger.warning(f"skills.list: failed to parse '{name}': {e}")
        return {"name": name, "error": str(e)}
    return {
        "name": s.name or name,
        "description": s.description,
        "argument_hint": s.argument_hint,
        "preconditions": s.preconditions,
        "outputs": s.outputs,
        "agents_used": s.agents_used,
        "hil_checkpoints": s.hil_checkpoints,
        "step_count": len(s.steps),
    }


@router.get("")
def list_all() -> Dict[str, Any]:
    names = list_skills()
    return {"count": len(names), "skills": [_skill_summary(n) for n in names]}


@router.get("/{name}")
def get_skill(name: str) -> Dict[str, Any]:
    if name not in set(list_skills()):
        raise HTTPException(status_code=404, detail=f"skill '/{name}' not found")
    return _skill_summary(name)
