"""Side-channel callbacks for tool / agent lifecycle.

Plan §9 rule 5: keep validation off the main path. These hooks log what
happened — they never raise, never mutate state, never hold up the agent.

Wired in agent_factory at construction time, not in agent code, so individual
agents stay ignorant of telemetry.
"""
from __future__ import annotations

from typing import Any, Dict, List, Optional
from uuid import UUID

from langchain_core.callbacks import BaseCallbackHandler

from ..logger import setup_logger

logger = setup_logger()


class ToolTraceHandler(BaseCallbackHandler):
    """Log each tool start / end with the file path involved (if any).

    Useful for spotting write-scope leaks: if a tool returns "Document saved
    to <path>" with a path outside the agent's scope, it shows up in the log
    immediately, not buried in the final transcript.
    """

    def __init__(self, agent_name: str, write_scope: Optional[str] = None) -> None:
        super().__init__()
        self.agent_name = agent_name
        self.write_scope = write_scope
        self._calls = 0

    def on_tool_start(
        self,
        serialized: Dict[str, Any],
        input_str: str,
        *,
        run_id: UUID,
        parent_run_id: Optional[UUID] = None,
        tags: Optional[List[str]] = None,
        metadata: Optional[Dict[str, Any]] = None,
        inputs: Optional[Dict[str, Any]] = None,
        **kwargs: Any,
    ) -> None:
        self._calls += 1
        name = serialized.get("name") if isinstance(serialized, dict) else "?"
        # Avoid blowing up on huge code blobs.
        snippet = (input_str or "")[:120].replace("\n", " ")
        logger.info(f"[trace {self.agent_name}] tool#{self._calls} start: {name}  in={snippet!r}")

    def on_tool_end(
        self,
        output: Any,
        *,
        run_id: UUID,
        parent_run_id: Optional[UUID] = None,
        **kwargs: Any,
    ) -> None:
        text = str(output)[:160].replace("\n", " ")
        logger.info(f"[trace {self.agent_name}] tool end: {text!r}")
        if self.write_scope and "Error: write_scope violation" in str(output):
            logger.warning(
                f"[trace {self.agent_name}] write_scope violation surfaced "
                f"(scope={self.write_scope!r}); inspect the agent reply."
            )

    def on_tool_error(
        self,
        error: BaseException,
        *,
        run_id: UUID,
        parent_run_id: Optional[UUID] = None,
        **kwargs: Any,
    ) -> None:
        logger.warning(f"[trace {self.agent_name}] tool error: {error!r}")
