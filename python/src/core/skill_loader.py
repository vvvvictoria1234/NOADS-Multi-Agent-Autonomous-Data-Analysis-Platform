"""Parse skill markdown files into typed Skill objects.

Skill file layout (see plan §7.2):

    ---
    <YAML frontmatter>
    ---
    # Steps
    ## Step 1: invoke <agent>
    <YAML block>
    ## Step 2: validate outputs
    <YAML block>
    ## Step N: return summary
    <YAML block>
"""
from __future__ import annotations

import re
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Dict, List, Optional

import yaml

from ..config import CONFIG_DIRECTORY


# ---- data model -----------------------------------------------------------

@dataclass
class OutputSpec:
    path: str
    shape: str = ""


@dataclass
class Instruction:
    mode: str
    task_id: str
    goal: str
    actions: List[str]
    outputs: List[OutputSpec]
    forbidden: List[str]


@dataclass
class Step:
    number: int
    header: str
    kind: str  # invoke_agent | invoke_skill | validate_outputs | return_summary | hil_checkpoint
    agent: Optional[str] = None
    skill: Optional[str] = None
    instruction: Optional[Instruction] = None
    with_args: Dict[str, Any] = field(default_factory=dict)
    check_exists: bool = True
    validate_shape: bool = False
    return_path: Optional[str] = None
    hil_prompt: Optional[str] = None
    on_reject: Optional[str] = None


@dataclass
class Skill:
    name: str
    description: str
    argument_hint: List[str]
    preconditions: List[str]
    outputs: List[str]
    agents_used: List[str]
    hil_checkpoints: List[str]
    steps: List[Step]
    source: str  # file path, for diagnostics


# ---- parsing --------------------------------------------------------------

_STEP_RE = re.compile(r"^##\s+Step\s+(\d+):\s*(.+?)\s*$", re.MULTILINE)


def _split_frontmatter(text: str) -> tuple[Dict[str, Any], str]:
    if not text.startswith("---"):
        raise ValueError("skill file must start with `---` frontmatter")
    parts = text.split("---", 2)
    if len(parts) < 3:
        raise ValueError("skill file frontmatter is not closed with `---`")
    fm = yaml.safe_load(parts[1]) or {}
    body = parts[2]
    return fm, body


def _parse_outputs(raw: Any) -> List[OutputSpec]:
    if not raw:
        return []
    out: List[OutputSpec] = []
    for item in raw:
        if isinstance(item, str):
            out.append(OutputSpec(path=item))
        elif isinstance(item, dict):
            out.append(OutputSpec(path=item["path"], shape=item.get("shape", "")))
        else:
            raise ValueError(f"invalid output entry: {item!r}")
    return out


def _parse_instruction(raw: Dict[str, Any]) -> Instruction:
    return Instruction(
        mode=str(raw.get("mode") or ""),
        task_id=str(raw.get("task_id") or ""),
        goal=str(raw.get("goal") or "").strip(),
        actions=list(raw.get("actions") or []),
        outputs=_parse_outputs(raw.get("outputs") or []),
        forbidden=list(raw.get("forbidden") or []),
    )


def _parse_step(number: int, header: str, body_yaml: str) -> Step:
    data = yaml.safe_load(body_yaml) or {}
    header_low = header.lower().strip()

    if header_low.startswith("invoke skill"):
        skill = header_low.replace("invoke skill", "").strip()
        return Step(
            number=number, header=header, kind="invoke_skill",
            skill=skill, with_args=dict(data.get("with") or {}),
        )
    if header_low.startswith("invoke"):
        agent = header_low.replace("invoke", "").strip()
        instr_raw = data.get("instruction")
        if not isinstance(instr_raw, dict):
            raise ValueError(f"step {number}: `instruction:` block is required for invoke-agent")
        return Step(
            number=number, header=header, kind="invoke_agent",
            agent=agent, instruction=_parse_instruction(instr_raw),
        )
    if header_low.startswith("validate"):
        return Step(
            number=number, header=header, kind="validate_outputs",
            check_exists=bool(data.get("check_exists", True)),
            validate_shape=bool(data.get("validate_shape", False)),
        )
    if header_low.startswith("return"):
        return Step(
            number=number, header=header, kind="return_summary",
            return_path=data.get("return") if isinstance(data, dict) else None,
        )
    if header_low.startswith("hil"):
        return Step(
            number=number, header=header, kind="hil_checkpoint",
            hil_prompt=str(data.get("prompt") or ""),
            on_reject=str(data.get("on_reject") or "abort"),
        )
    raise ValueError(f"step {number}: unknown step kind for header {header!r}")


def _parse_steps(body: str) -> List[Step]:
    matches = list(_STEP_RE.finditer(body))
    if not matches:
        raise ValueError("no `## Step N:` headers found")

    steps: List[Step] = []
    for i, m in enumerate(matches):
        num = int(m.group(1))
        header = m.group(2)
        start = m.end()
        end = matches[i + 1].start() if i + 1 < len(matches) else len(body)
        block = body[start:end].strip()
        steps.append(_parse_step(num, header, block))
    return steps


def parse_skill(text: str, source: str = "<inline>") -> Skill:
    fm, body = _split_frontmatter(text)
    return Skill(
        name=str(fm.get("name") or ""),
        description=str(fm.get("description") or ""),
        argument_hint=list(fm.get("argument-hint") or []),
        preconditions=list(fm.get("preconditions") or []),
        outputs=list(fm.get("outputs") or []),
        agents_used=list(fm.get("agents_used") or []),
        hil_checkpoints=list(fm.get("hil_checkpoints") or []),
        steps=_parse_steps(body),
        source=source,
    )


def load_skill(name: str) -> Skill:
    path = Path(CONFIG_DIRECTORY) / "skills" / f"{name}.md"
    if not path.exists():
        raise FileNotFoundError(f"skill file missing: {path}")
    return parse_skill(path.read_text(encoding="utf-8"), source=str(path))


def list_skills() -> List[str]:
    root = Path(CONFIG_DIRECTORY) / "skills"
    if not root.exists():
        return []
    return sorted(p.stem for p in root.glob("*.md"))
