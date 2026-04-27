"""Human-in-the-loop checkpoints (CLI flavor).

Used by skill_runner when a `hil_checkpoint` step fires. Plan §7.4 shows two
reject behaviours: `abort` and `loop_to_step N`. We don't pause+resume across
processes here — for the CLI it's just a blocking `input()`.

Test / CI / scripted runs can set `NOADS_HIL=auto` to always confirm; this lets
`/do-all` run end-to-end without a human at the keyboard.
"""
from __future__ import annotations

import os
import sys
from dataclasses import dataclass
from typing import Optional


_POSITIVE = {"y", "yes", "1", "true", "t", "ok", "是", "好", "继续", "确认", "确定"}
_NEGATIVE = {"n", "no", "0", "false", "f", "abort", "stop", "否", "停"}


@dataclass
class HilDecision:
    confirmed: bool
    raw: str             # what the user typed (or "auto" / "noninteractive")


def _auto_mode() -> Optional[str]:
    """Returns the override value or None if interactive."""
    val = (os.getenv("NOADS_HIL") or "").strip().lower()
    if val in {"auto", "yes", "y", "1", "true"}:
        return "auto-yes"
    if val in {"no", "n", "0", "false", "abort"}:
        return "auto-no"
    return None


def confirm(prompt: str) -> HilDecision:
    """Block until the user confirms / rejects. Returns a HilDecision."""
    override = _auto_mode()
    if override is not None:
        confirmed = override == "auto-yes"
        print(f"[hil] {prompt}  -> {override}", file=sys.stderr)
        return HilDecision(confirmed=confirmed, raw=override)

    if not sys.stdin.isatty():
        # Pipe / non-interactive without explicit override — fail closed.
        print(
            f"[hil] {prompt}\n"
            "[hil] non-interactive stdin and NOADS_HIL not set; treating as REJECT.",
            file=sys.stderr,
        )
        return HilDecision(confirmed=False, raw="noninteractive")

    print(f"\n[hil] {prompt}", file=sys.stderr)
    try:
        answer = input("  [y/n] > ").strip().lower()
    except (EOFError, KeyboardInterrupt):
        print("[hil] aborted by user (EOF/Ctrl-C)", file=sys.stderr)
        return HilDecision(confirmed=False, raw="interrupt")

    if answer in _POSITIVE:
        return HilDecision(confirmed=True, raw=answer)
    if answer in _NEGATIVE or answer == "":
        return HilDecision(confirmed=False, raw=answer or "<empty>")
    # Unrecognized -> conservative reject (fail closed).
    print(f"[hil] unrecognized answer {answer!r}; treating as REJECT.", file=sys.stderr)
    return HilDecision(confirmed=False, raw=answer)


def parse_on_reject(spec: str) -> tuple[str, Optional[int]]:
    """Parse `on_reject:` spec from skill markdown.

    Supported:
      "abort"            -> ("abort", None)
      "loop_to_step 4"   -> ("loop", 4)
      ""                 -> ("abort", None)
    """
    spec = (spec or "").strip()
    if not spec or spec == "abort":
        return ("abort", None)
    if spec.startswith("loop_to_step"):
        rest = spec.replace("loop_to_step", "").strip()
        if rest.isdigit():
            return ("loop", int(rest))
    raise ValueError(f"unsupported on_reject spec: {spec!r}")
