"""GET /api/v1/agents — list registered agents and their static metadata."""
from __future__ import annotations

from pathlib import Path
from typing import Any, Dict, List

import yaml
from fastapi import APIRouter, HTTPException

from ..config import CONFIG_DIRECTORY
from ..logger import setup_logger

logger = setup_logger()

router = APIRouter(prefix="/api/v1/agents", tags=["agents"])


def _agent_dirs() -> List[Path]:
    root = Path(CONFIG_DIRECTORY) / "agents"
    if not root.exists():
        return []
    # Skip _shared (rules / templates) and any dotfiles.
    return sorted(
        d for d in root.iterdir()
        if d.is_dir() and not d.name.startswith(("_", "."))
    )


def _read_agent(d: Path) -> Dict[str, Any]:
    cfg_path = d / "config.yaml"
    md_path = d / "AGENT.md"
    cfg: Dict[str, Any] = {}
    if cfg_path.exists():
        try:
            cfg = yaml.safe_load(cfg_path.read_text(encoding="utf-8")) or {}
        except yaml.YAMLError as e:
            logger.warning(f"agents.list: bad yaml at {cfg_path}: {e}")
            cfg = {}
    model = cfg.get("model") or {}
    contract = cfg.get("output_contract") or {}
    role = ""
    if md_path.exists():
        # First non-empty, non-heading line as a one-liner role hint.
        for line in md_path.read_text(encoding="utf-8").splitlines():
            s = line.strip()
            if s and not s.startswith("#"):
                role = s
                break
    return {
        "name": d.name,
        "role": role,
        "model": {
            "provider": model.get("provider", "qwen"),
            "name": model.get("name"),
            "temperature": model.get("temperature"),
            "max_iterations": model.get("max_iterations"),
        },
        "tools": list(cfg.get("tools") or []),
        "write_scope": contract.get("write_scope"),
        "can_call_agents": cfg.get("can_call_agents", []),
    }


@router.get("")
def list_agents() -> Dict[str, Any]:
    agents = [_read_agent(d) for d in _agent_dirs()]
    return {"count": len(agents), "agents": agents}


@router.get("/{name}")
def get_agent(name: str) -> Dict[str, Any]:
    d = Path(CONFIG_DIRECTORY) / "agents" / name
    if not d.is_dir() or name.startswith(("_", ".")):
        raise HTTPException(status_code=404, detail=f"agent '{name}' not found")
    return _read_agent(d)
