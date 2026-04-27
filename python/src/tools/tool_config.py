"""Tool-layer limits used by execute_code / read_document / write_document.

Minimal defaults for M2; can be externalized to YAML in a later milestone.
"""
from dataclasses import dataclass, field
from typing import List


@dataclass
class ExecutionConfig:
    timeout_seconds: int = 60
    max_memory_mb: int = 1024
    max_output_chars: int = 50_000
    progress_timeout_seconds: int = 30
    blocked_patterns: List[str] = field(default_factory=lambda: [
        "rm -rf /",
        "shutil.rmtree",
        "os.system(",
        ":(){ :|:& };:",
    ])


@dataclass
class FileOpsConfig:
    max_read_bytes: int = 10 * 1024 * 1024
    max_read_lines: int = 5_000
    max_write_bytes: int = 10 * 1024 * 1024


@dataclass
class ToolConfig:
    execution: ExecutionConfig = field(default_factory=ExecutionConfig)
    file_ops: FileOpsConfig = field(default_factory=FileOpsConfig)
    enable_security_scan: bool = True
    enable_write_validation: bool = True

    def to_dict(self):
        return {
            "execution": self.execution.__dict__,
            "file_ops": self.file_ops.__dict__,
            "enable_security_scan": self.enable_security_scan,
            "enable_write_validation": self.enable_write_validation,
        }


TOOL_CONFIG = ToolConfig()
