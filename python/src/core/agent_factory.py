"""Load an agent from `config/agents/<name>/{AGENT.md,config.yaml}`."""
from __future__ import annotations
from pathlib import Path
from typing import Dict, Any

import yaml

from .agent_base import BaseAgent, inject_write_scope
from ..config import CONFIG_DIRECTORY
from ..llm.qwen import QwenProvider
from ..logger import setup_logger
from ..tools.factory import ToolFactory

logger = setup_logger()

_REQUIRED_KEYS = ("model", "tools", "can_call_agents", "output_contract")


def _build_llm(model_cfg: Dict[str, Any]):
    provider = model_cfg.get("provider", "qwen")
    if provider != "qwen":
        raise ValueError(f"Only qwen provider is supported in MVP, got '{provider}'")
    build = QwenProvider().get_model_class()
    return build(
        model=model_cfg["name"],
        temperature=model_cfg.get("temperature", 0.3),
    )


def _compose_system_prompt(agent_dir: Path, rules: list) -> str:
    parts = [(agent_dir / "AGENT.md").read_text(encoding="utf-8").strip()]
    for rel in rules or []:
        shared = Path(CONFIG_DIRECTORY) / "agents" / rel
        if shared.exists():
            parts.append(shared.read_text(encoding="utf-8").strip())
        else:
            logger.warning(f"Rules file not found (skipped): {shared}")
    return "\n\n---\n\n".join(parts)


def load_agent(name: str) -> BaseAgent:
    """Load + validate an agent config. Raises ValueError on schema violation."""
    agent_dir = Path(CONFIG_DIRECTORY) / "agents" / name
    cfg_path = agent_dir / "config.yaml"
    if not cfg_path.exists():
        raise FileNotFoundError(f"Agent config missing: {cfg_path}")

    config = yaml.safe_load(cfg_path.read_text(encoding="utf-8"))

    missing = [k for k in _REQUIRED_KEYS if k not in config]
    if missing:
        raise ValueError(f"Agent '{name}': config.yaml missing keys {missing}")

    # Iron rule (§6.5 / §6.7): agent MUST NOT call other agents.
    cca = config["can_call_agents"]
    if cca != []:
        raise ValueError(
            f"Agent '{name}': can_call_agents MUST be [] (got {cca!r}). "
            "Agents never hand off to other agents."
        )

    llm = _build_llm(config["model"])

    tools = ToolFactory.get_tools(config["tools"])
    scope = (config.get("output_contract") or {}).get("write_scope")
    tools = inject_write_scope(tools, scope)
    if not tools:
        raise ValueError(f"Agent '{name}': no tools resolved from {config['tools']}")

    system_prompt = _compose_system_prompt(agent_dir, config.get("rules", []))
    max_iter = config["model"].get("max_iterations", 10)

    logger.info(
        f"Loaded agent '{name}': model={config['model']['name']}, "
        f"tools={[t.name for t in tools]}, write_scope={scope!r}"
    )
    return BaseAgent(
        name=name,
        system_prompt=system_prompt,
        tools=tools,
        llm=llm,
        max_iterations=max_iter,
    )
