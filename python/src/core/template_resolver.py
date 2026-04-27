"""Resolve `{var}` placeholders in skill templates.

M3 scope: only `{var}` substitution. `@file` / `!cmd` forms declared in plan §8
are deferred — no current skill uses them.
"""
from __future__ import annotations
import re
from dataclasses import fields, is_dataclass, replace
from typing import Any, Dict

_VAR_RE = re.compile(r"\{([a-zA-Z_][a-zA-Z0-9_]*)\}")

_DATASET_EXTS = (".csv", ".tsv", ".json", ".xlsx", ".parquet")


def derive_extras(args: Dict[str, str]) -> Dict[str, str]:
    """Add convenience vars users don't have to pass. Currently: `dataset_stem`.

    Skills reference `{dataset}` for the full filename (for `data_storage/{dataset}`)
    and `{dataset_stem}` for clean output filenames.
    """
    out = dict(args)
    ds = out.get("dataset")
    if ds and "dataset_stem" not in out:
        stem = ds
        for ext in _DATASET_EXTS:
            if stem.lower().endswith(ext):
                stem = stem[: -len(ext)]
                break
        out["dataset_stem"] = stem
    return out


def resolve(template: str, args: Dict[str, str]) -> str:
    """Replace `{name}` with args[name]. Unknown `{name}` is left as-is."""
    def sub(m: "re.Match[str]") -> str:
        key = m.group(1)
        return str(args[key]) if key in args else m.group(0)
    return _VAR_RE.sub(sub, template)


def resolve_deep(obj: Any, args: Dict[str, str]) -> Any:
    """Walk str / list / dict / dataclass recursively, resolving all strings."""
    if isinstance(obj, str):
        return resolve(obj, args)
    if isinstance(obj, list):
        return [resolve_deep(x, args) for x in obj]
    if isinstance(obj, tuple):
        return tuple(resolve_deep(x, args) for x in obj)
    if isinstance(obj, dict):
        return {k: resolve_deep(v, args) for k, v in obj.items()}
    if is_dataclass(obj) and not isinstance(obj, type):
        updates = {f.name: resolve_deep(getattr(obj, f.name), args) for f in fields(obj)}
        return replace(obj, **updates)
    return obj
