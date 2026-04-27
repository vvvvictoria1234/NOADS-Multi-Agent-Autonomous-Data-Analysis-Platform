"""Execute a compiled skill: resolve args → invoke agent per step → validate outputs.

Architecture (plan §7.5):
  - For each invoke_agent step: build TASK PREFIX (§7.3) + four-segment instruction,
    hand to the agent via `BaseAgent.run`, record declared outputs.
  - For each validate_outputs step: check the previous step's declared outputs
    exist (and optionally that JSON parses / markdown is non-empty).
  - invoke_skill / hil_checkpoint are recognised but deferred to M5.
"""
from __future__ import annotations

import json
import os
from dataclasses import dataclass
from typing import Dict, List, Optional

from queue import Empty as _QueueEmpty

from .agent_factory import load_agent
from .callbacks import ToolTraceHandler
from .hil import confirm as hil_confirm, parse_on_reject
from .skill_loader import Instruction, OutputSpec, Skill, Step, load_skill
from .template_resolver import derive_extras, resolve_deep
from ..api.events import SSEEventCallback, get_current_bus
from ..api.run_registry import get_current_run_control
from ..logger import setup_logger

logger = setup_logger()


class SkillError(Exception):
    """Skill execution failed with a reason worth surfacing to the user."""


class StepFailure(SkillError):
    pass


# ---- TASK PREFIX + instruction assembly -----------------------------------

_MODE_PREAMBLE = {
    "inspect":    "本次你扮演 **数据初检员**：只列 schema 与样例，不做统计、不下结论。",
    "quality":    "本次你扮演 **质量检查员**：评估数据可用性、打分、列问题。你不是探索分析师，不是假设生成器。",
    "explore":    "本次你扮演 **探索分析师**：找模式、挖洞察、给量化证据。你不是质量检查员，不是假设生成器。",
    "hypothesis": "本次你扮演 **假设生成器**：给可证伪的 H0/H1 + 观测指标 + 验证路径。你不是描述分析师，不是质量评估员。",
}


def _fmt_task_message(instr: Instruction) -> str:
    """Assemble TASK PREFIX + INSTRUCTION + CONTRACT + FORBIDDEN for one agent invocation.

    Plan §7.3: put this at prompt end where Qwen's attention peaks — i.e. send it
    as the user message. The agent's system prompt (AGENT.md + rules) stays stable
    across all skill calls; only this message changes per mode.
    """
    mode = (instr.mode or "").lower()
    mode_tag = mode.upper() if mode else "TASK"

    lines: List[str] = []
    lines.append("========================")
    lines.append(f"当前任务模式：{mode_tag}")
    lines.append(f"任务 ID：{instr.task_id}")
    lines.append("========================")
    if mode in _MODE_PREAMBLE:
        lines.append("")
        lines.append(_MODE_PREAMBLE[mode])

    lines.append("")
    lines.append("## 目标")
    lines.append(instr.goal)

    lines.append("")
    lines.append("## 你必须完成的动作")
    for a in instr.actions:
        lines.append(f"- {a}")

    lines.append("")
    lines.append("## 产出契约（必须严格按路径和形状写入）")
    for o in instr.outputs:
        lines.append(f"- 路径：`{o.path}`")
        if o.shape:
            shape = o.shape.strip()
            lines.append("  要求形状：")
            for sl in shape.splitlines():
                lines.append(f"    {sl}")

    if instr.forbidden:
        lines.append("")
        lines.append("## 禁止")
        for f in instr.forbidden:
            lines.append(f"- {f}")

    # Per-output write checklist. Qwen tends to call write_document once and
    # claim DONE even when contract demands two files; an explicit numbered
    # list here closes that hole.
    n = len(instr.outputs)
    if n > 0:
        lines.append("")
        lines.append(f"## 落盘检查清单（必须 {n} 个文件全部写入）")
        for i, o in enumerate(instr.outputs, 1):
            lines.append(f"  {i}. 调用 write_document（或对应写盘工具），file_name='{o.path}'")
        lines.append(
            f"少写任何一个都算 TASK_INCOMPLETE。chat 最终回复只写 `DONE: ...`，"
            f"不要把文件内容粘贴到回复里。"
        )

    lines.append("")
    lines.append(
        "完成全部产出后以 `DONE: <一句话结果>` 结束；"
        "若无法完成，输出 `TASK_INCOMPLETE: <原因>` 立即停止（不要继续烧 token）。"
    )
    return "\n".join(lines)


# ---- output_contract validation ------------------------------------------

@dataclass
class _RunState:
    last_outputs: List[OutputSpec]
    last_agent_reply: str = ""


def _validate_outputs(step: Step, state: _RunState) -> None:
    errors: List[str] = []
    for o in state.last_outputs:
        p = o.path
        if step.check_exists and not os.path.exists(p):
            errors.append(f"missing output: {p}")
            continue
        if step.validate_shape and os.path.exists(p):
            errors.extend(_shape_errors(o))
    if errors:
        raise StepFailure(
            "output_contract violated:\n  - " + "\n  - ".join(errors)
            + f"\n\nAgent last reply:\n{state.last_agent_reply[:800]}"
        )


def _shape_errors(o: OutputSpec) -> List[str]:
    """Cheap shape check. Strict schema matching is out-of-scope for M3."""
    errs: List[str] = []
    try:
        text = open(o.path, encoding="utf-8").read()
    except OSError as e:
        return [f"unreadable: {o.path}: {e}"]

    if not text.strip():
        errs.append(f"empty file: {o.path}")
        return errs

    if o.path.endswith(".json"):
        try:
            json.loads(text)
        except json.JSONDecodeError as e:
            errs.append(f"invalid JSON: {o.path}: {e}")
    elif o.path.endswith(".md"):
        if not any(line.lstrip().startswith("#") for line in text.splitlines()):
            errs.append(f"markdown has no heading: {o.path}")
    return errs


# ---- step dispatchers -----------------------------------------------------

def _run_invoke_agent(step: Step, state: _RunState) -> None:
    assert step.agent and step.instruction
    agent = load_agent(step.agent)
    msg = _fmt_task_message(step.instruction)
    logger.info(
        f"[skill] step {step.number} invoke {step.agent} mode={step.instruction.mode!r} "
        f"outputs={[o.path for o in step.instruction.outputs]}"
    )
    callbacks: List = [ToolTraceHandler(step.agent)]
    bus = get_current_bus()
    if bus is not None:
        bus.emit_threadsafe(
            "agent_invoke",
            step=step.number,
            agent=step.agent,
            mode=step.instruction.mode,
            outputs=[o.path for o in step.instruction.outputs],
        )
        callbacks.append(SSEEventCallback(bus, step.agent))
    reply = agent.run(msg, callbacks=callbacks)
    state.last_outputs = list(step.instruction.outputs)
    state.last_agent_reply = reply or ""


def _run_invoke_skill(step: Step, state: _RunState) -> None:
    """Recursive skill call (used by /do-all). step.with_args is already resolved."""
    assert step.skill
    sub = load_skill(step.skill)
    logger.info(
        f"[skill] step {step.number} invoke skill /{step.skill} with={step.with_args}"
    )
    sub_result = run_skill(sub, dict(step.with_args))
    state.last_agent_reply = sub_result or ""


def _run_hil(step: Step) -> "tuple[bool, Optional[int]]":
    """Returns (continue?, loop_target_step_number).

    (True, None)   -> proceed to next step
    (False, N)     -> jump back to step number N (loop_to_step N)
    Raises         -> abort the skill cleanly

    Three execution modes, in priority order:
      1. Phase 3 / Spring Boot: a RunControl is bound and provides a hil_queue.
         We emit `hil_request`, then block on the queue until the gateway
         posts the user's answer (or fires cancel_event).
      2. Phase 2 SSE without RunControl: emit hil_request + hil_response and
         auto-confirm so legacy /api/v1/sessions paths still complete.
      3. CLI: blocking input() via hil.confirm.
    """
    bus = get_current_bus()
    rc = get_current_run_control()
    prompt = step.hil_prompt or ""

    if rc is not None:
        # Real pause/resume through the gateway. We hold the run thread on a
        # queue; /internal/runs/{run_id}/resume puts the answer.
        if bus is not None:
            bus.emit_threadsafe(
                "hil_request",
                step=step.number,
                prompt=prompt,
                checkpoint=step.number,
            )
        answer = _wait_for_hil_answer(rc, step.number)
        if bus is not None:
            bus.emit_threadsafe(
                "hil_response", step=step.number, answer=answer
            )
        return _interpret_hil_answer(step, answer)

    if bus is not None:
        # Phase 2 fallback: legacy /api/v1/sessions/{sid}/run path.
        bus.emit_threadsafe("hil_request", step=step.number, prompt=prompt)
        bus.emit_threadsafe(
            "hil_response", step=step.number, answer="auto-yes",
            note="Phase 2 MVP auto-confirms; pause/resume needs RunControl."
        )
        return (True, None)

    decision = hil_confirm(prompt)
    if decision.confirmed:
        return (True, None)
    behavior, target = parse_on_reject(step.on_reject or "abort")
    if behavior == "abort":
        raise SkillError(
            f"step {step.number}: HIL rejected (`{decision.raw}`); "
            f"on_reject=abort -> stopping skill."
        )
    return (False, target)


def _wait_for_hil_answer(rc, checkpoint_no: int) -> str:
    """Block until either an answer arrives on the queue or cancel fires.

    Cancel preempts any pending HIL — we surface it as a `__cancelled__`
    sentinel and let the caller raise, which mirrors how SkillError aborts
    the run loop.
    """
    while True:
        if rc.cancel_event.is_set():
            return "__cancelled__"
        try:
            return rc.hil_queue.get(timeout=0.5)
        except _QueueEmpty:
            continue


def _interpret_hil_answer(step: Step, answer: str) -> "tuple[bool, Optional[int]]":
    """Map the gateway's answer string into (continue?, loop_target)."""
    if answer == "__cancelled__":
        raise SkillError(f"step {step.number}: HIL cancelled by gateway.")

    normalized = (answer or "").strip().lower()
    positive = normalized in {"y", "yes", "ok", "confirm", "continue", "1", "true"}
    if positive or (normalized and not normalized in {"n", "no", "abort", "0", "false"}):
        # Treat anything non-trivially provided (including free-text guidance
        # the user typed) as confirm-with-comment. Comment text becomes
        # available to subsequent steps via state, but step.next is unchanged.
        return (True, None)

    behavior, target = parse_on_reject(step.on_reject or "abort")
    if behavior == "abort":
        raise SkillError(
            f"step {step.number}: HIL rejected (answer={answer!r}); "
            f"on_reject=abort -> stopping skill."
        )
    return (False, target)


def _check_cancel(step_number: int) -> None:
    """Bail out at step boundaries if the gateway fired cancel_event."""
    rc = get_current_run_control()
    if rc is not None and rc.is_cancelled():
        raise SkillError(f"run cancelled before step {step_number}")


def _run_return(step: Step, state: _RunState) -> Optional[str]:
    if not step.return_path:
        return state.last_agent_reply or None
    if os.path.exists(step.return_path):
        return open(step.return_path, encoding="utf-8").read()
    return f"[return target missing: {step.return_path}]"


# ---- public API -----------------------------------------------------------

def run_skill(skill: Skill, args: Dict[str, str]) -> str:
    """Execute a parsed skill. Returns the final summary string."""
    args = derive_extras(dict(args))
    missing = [h for h in skill.argument_hint if h not in args]
    if missing:
        raise SkillError(
            f"skill '{skill.name}' missing argument(s): {missing}. "
            f"Expected order: {skill.argument_hint}"
        )

    resolved = resolve_deep(skill, args)
    state = _RunState(last_outputs=[])
    final: Optional[str] = None

    steps = resolved.steps
    # Map step.number -> index, so `loop_to_step N` can jump (numbers are
    # author-supplied and may not equal index+1 if the author skips numbers).
    by_number = {s.number: i for i, s in enumerate(steps)}

    bus = get_current_bus()

    i = 0
    loop_guard = 0
    max_loops = 32
    while i < len(steps):
        loop_guard += 1
        if loop_guard > max_loops:
            raise SkillError(
                f"skill '{skill.name}' exceeded {max_loops} step iterations "
                f"(likely a HIL loop_to_step ping-pong)."
            )
        step = steps[i]
        # Cancel signal lands at step boundaries — long agent calls can't be
        # killed mid-flight, but every new step rechecks before invoking.
        _check_cancel(step.number)
        if bus is not None:
            bus.emit_threadsafe(
                "step_start", skill=skill.name, step=step.number, kind=step.kind,
                header=step.header,
            )
        try:
            if step.kind == "invoke_agent":
                _run_invoke_agent(step, state)
            elif step.kind == "invoke_skill":
                _run_invoke_skill(step, state)
            elif step.kind == "validate_outputs":
                _validate_outputs(step, state)
            elif step.kind == "return_summary":
                final = _run_return(step, state)
            elif step.kind == "hil_checkpoint":
                keep_going, loop_target = _run_hil(step)
                if not keep_going and loop_target is not None:
                    if loop_target not in by_number:
                        raise SkillError(
                            f"step {step.number}: loop_to_step {loop_target} "
                            f"references a non-existent step (have {sorted(by_number)})."
                        )
                    if bus is not None:
                        bus.emit_threadsafe(
                            "step_end", skill=skill.name, step=step.number,
                            status="loop", target=loop_target,
                        )
                    i = by_number[loop_target]
                    continue
            else:
                raise SkillError(f"step {step.number}: unknown kind {step.kind!r}")
        except Exception as e:
            if bus is not None:
                bus.emit_threadsafe(
                    "step_end", skill=skill.name, step=step.number,
                    status="error", error=str(e)[:400],
                )
            raise
        if bus is not None:
            bus.emit_threadsafe(
                "step_end", skill=skill.name, step=step.number, status="ok",
            )
        i += 1

    return final or state.last_agent_reply or "[skill produced no output]"


def run_skill_cli(name: str, positional: List[str]) -> str:
    """Entry point from main.py: /skill arg1 arg2 ..."""
    skill = load_skill(name)
    hint = skill.argument_hint
    if len(positional) < len(hint):
        raise SkillError(
            f"/{name} expects {len(hint)} argument(s): {hint}. "
            f"Got {positional}."
        )
    args = dict(zip(hint, positional))
    return run_skill(skill, args)
