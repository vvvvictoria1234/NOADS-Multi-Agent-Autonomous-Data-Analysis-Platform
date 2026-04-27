"""Path / content validators. Thin for M2 — write_scope is enforced one layer up
by `agent_base.inject_write_scope`, so these only do cheap sanity checks.
"""
import os
from .tool_config import TOOL_CONFIG


class PathValidator:
    @staticmethod
    def validate_read(path: str) -> None:
        if not os.path.exists(path):
            raise ValueError(f"File not found: {path}")
        size = os.path.getsize(path)
        if size > TOOL_CONFIG.file_ops.max_read_bytes:
            raise ValueError(
                f"File too large ({size} bytes > "
                f"{TOOL_CONFIG.file_ops.max_read_bytes} limit): {path}"
            )

    @staticmethod
    def validate_write(path: str) -> None:
        # Agent-layer write_scope is the authoritative guard; nothing to do here.
        return None


class ContentValidator:
    @staticmethod
    def validate_and_log(content: str, path: str):
        if content is None or content == "":
            return False, "empty content"
        if len(content.encode("utf-8")) > TOOL_CONFIG.file_ops.max_write_bytes:
            return False, "content exceeds max_write_bytes"
        warnings = []
        for marker in ("TODO", "FIXME"):
            if marker in content:
                warnings.append(f"content contains {marker}")
        return True, "; ".join(warnings)
