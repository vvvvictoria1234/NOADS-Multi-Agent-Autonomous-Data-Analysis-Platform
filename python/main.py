"""NOADS CLI entry point.

Two invocation forms:
  python main.py /skill arg1 arg2 ...        # skill or meta dispatch via workflow (M4)
  python main.py --agent <name> --task <...> # explicit agent invocation (M2 escape hatch)
"""
from __future__ import annotations
import argparse
import os
import sys

# Windows PowerShell defaults to a GBK code page; CJK reports can contain
# characters outside GBK (e.g. '¥' / curly quotes / em-dashes) and a naive
# `print()` then dies with UnicodeEncodeError. Force UTF-8 with `replace` for
# safety before any I/O happens.
for _stream_attr in ("stdout", "stderr"):
    _stream = getattr(sys, _stream_attr, None)
    if _stream and hasattr(_stream, "reconfigure"):
        try:
            _stream.reconfigure(encoding="utf-8", errors="replace")
        except Exception:
            pass


def _warn_if_no_key() -> None:
    if not os.getenv("DASHSCOPE_API_KEY"):
        print(
            "[warn] DASHSCOPE_API_KEY is not set — Qwen calls will fail. "
            "Set it in .env or your shell before running.",
            file=sys.stderr,
        )


def _explicit_agent(argv: list[str]) -> int:
    parser = argparse.ArgumentParser(
        prog="noads", description="NOADS — explicit agent invocation."
    )
    parser.add_argument("--agent", required=True)
    parser.add_argument("--task", required=True)
    args = parser.parse_args(argv)

    from src.core.agent_factory import load_agent

    _warn_if_no_key()
    agent = load_agent(args.agent)
    print(f"[noads] agent={agent.name} iter_cap={agent.max_iterations} "
          f"tools={[t.name for t in agent.tools]}", file=sys.stderr)
    print("-" * 60, file=sys.stderr)
    print(agent.run(args.task))
    return 0


def main() -> int:
    argv = sys.argv[1:]
    if any(a == "--agent" for a in argv):
        return _explicit_agent(argv)

    from src.core.workflow import run_argv
    from src.core.intent_router import route_argv

    intent = route_argv(argv)
    if intent.kind == "skill":
        _warn_if_no_key()
        print(f"[noads] skill=/{intent.skill} args={intent.args}", file=sys.stderr)
        print("-" * 60, file=sys.stderr)
    elif intent.kind == "agent":
        _warn_if_no_key()
        print(f"[noads] agent={intent.agent} task={intent.task!r}", file=sys.stderr)
        print("-" * 60, file=sys.stderr)

    result = run_argv(argv)
    print(result if result else "[no output]")
    return 0 if not result.startswith("[skill error]") and not result.startswith("[router]") else 2


if __name__ == "__main__":
    sys.exit(main())
