"""Thin LangGraph ReAct wrapper + write_scope tool injection (M2)."""
from __future__ import annotations
import os
from dataclasses import dataclass, field
from typing import Any, List, Optional

from langchain_core.tools import BaseTool, StructuredTool
from langgraph.errors import GraphRecursionError
from langgraph.prebuilt import create_react_agent

# tool name -> kwarg that carries the target file path.
# `execute_code` is intentionally NOT listed here — its `codefile_name` is an
# ephemeral scratch file, not an agent deliverable. We redirect it to `_raw/`
# unconditionally via `_redirect_execute_code` so it never pollutes a real
# blackboard dir (analysis/ / charts/ / code/ / reports/).
_WRITE_PATH_ARG = {
    "write_file": "file_name", "write_document": "file_name",
    "create_document": "file_name", "edit_document": "file_name",
}


def _path_in_scope(path: str, scope: str) -> bool:
    if not path:
        return True
    norm = os.path.normpath(path).replace("\\", "/").lstrip("./")
    s = scope.strip("/").strip("\\").replace("\\", "/").lstrip("./")
    return norm == s or norm.startswith(s + "/")


def _wrap_scoped(inner: BaseTool, scope: str, path_arg: str) -> BaseTool:
    """Return a StructuredTool that rejects writes outside `scope`."""
    inner_invoke = inner.invoke

    def scoped(**kwargs):
        target = kwargs.get(path_arg) or ""
        if target and not _path_in_scope(target, scope):
            return (
                f"Error: write_scope violation. Your write_scope is '{scope}/'. "
                f"Attempted '{target}'. Rewrite the path to live inside '{scope}/'."
            )
        return inner_invoke(kwargs)

    return StructuredTool.from_function(
        func=scoped, name=inner.name,
        description=f"{inner.description}\n\n[write_scope] Only '{scope}/' is writable.",
        args_schema=inner.args_schema,
    )


def _redirect_execute_code(inner: BaseTool) -> BaseTool:
    """Route every `execute_code` call's temp .py file to `_raw/`.

    The file the tool writes to disk is plumbing, not an artifact. We strip any
    directory the model picked and always land the file under `_raw/<basename>`.
    """
    inner_invoke = inner.invoke

    def scoped(**kwargs):
        bare = os.path.basename(kwargs.get("codefile_name") or "code.py") or "code.py"
        kwargs["codefile_name"] = f"_raw/{bare}"
        return inner_invoke(kwargs)

    return StructuredTool.from_function(
        func=scoped, name=inner.name,
        description=f"{inner.description}\n\n[sandbox] Code files always land in '_raw/'.",
        args_schema=inner.args_schema,
    )


def inject_write_scope(tools: List[BaseTool], scope: Optional[str]) -> List[BaseTool]:
    """Wrap tools: write-capable ones are confined to `scope`; execute_code's
    scratch file is redirected to `_raw/` regardless of scope."""
    out: List[BaseTool] = []
    for t in tools:
        if t.name == "execute_code":
            out.append(_redirect_execute_code(t))
        elif scope and t.name in _WRITE_PATH_ARG:
            out.append(_wrap_scoped(t, scope, _WRITE_PATH_ARG[t.name]))
        else:
            out.append(t)
    return out


@dataclass
class BaseAgent:
    """Minimal ReAct agent: system prompt + tools + LLM + iter cap."""
    name: str
    system_prompt: str
    tools: List[BaseTool]
    llm: Any
    max_iterations: int = 10
    _graph: Any = field(default=None, init=False, repr=False)

    def _compile(self):
        if self._graph is None:
            self._graph = create_react_agent(self.llm, self.tools, prompt=self.system_prompt)
        return self._graph

    def run(self, task: str, callbacks: Optional[list] = None) -> str:
        # Each ReAct iteration = multiple graph transitions (agent -> tools -> agent).
        # Give ~5x headroom so file writes complete even if model makes extra passes.
        limit = self.max_iterations * 5
        graph = self._compile()
        cfg: dict = {"recursion_limit": limit}
        if callbacks:
            cfg["callbacks"] = callbacks
        try:
            result = graph.invoke(
                {"messages": [("user", task)]},
                config=cfg,
            )
        except GraphRecursionError:
            # Iteration cap hit. Files already written (if any) stay on disk; the
            # skill's output_contract validator will decide success/failure.
            return (
                f"TASK_INCOMPLETE: recursion limit ({limit}) reached. "
                "Tool calls may have partially succeeded; check output files."
            )
        msgs = result.get("messages", [])
        if os.getenv("NOADS_DEBUG_TRACE"):
            import sys as _s
            for i, m in enumerate(msgs):
                role = getattr(m, "type", type(m).__name__)
                content = getattr(m, "content", "")
                tcs = getattr(m, "tool_calls", None) or []
                print(f"[trace {i}] {role} content={content[:200]!r} "
                      f"tool_calls={[tc.get('name') for tc in tcs]}",
                      file=_s.stderr)
        # Walk back to the last message with real content (skip empty AI messages
        # that fired tool calls but produced no text).
        for m in reversed(msgs):
            c = getattr(m, "content", "") or ""
            if c.strip():
                return c
        return ""
