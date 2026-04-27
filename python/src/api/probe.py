"""POST /internal/probe — describe a CSV/dataset that lives at an absolute path.

Spring Boot owns the filesystem (per business-layer §7.3); when it accepts an
upload it pulls the file to its own storage tree, then asks Python to describe
the schema. Python never receives the byte stream — only a path it can read.

Probe is intentionally lightweight: pandas read with `nrows=N` gives column
names, dtypes, and a small sample without parsing the whole file. The full
quality assessment is the job of the `/quality` skill, which probe does not
replicate.
"""
from __future__ import annotations

import os
from pathlib import Path
from typing import Any, Dict, List, Optional

import pandas as pd
from fastapi import APIRouter, HTTPException
from pydantic import BaseModel, Field

from ..logger import setup_logger

logger = setup_logger()

router = APIRouter(prefix="/internal", tags=["internal"])


class ProbeRequest(BaseModel):
    path: str = Field(..., description="Absolute filesystem path to the dataset file.")
    sample_rows: int = Field(default=5, ge=0, le=100,
                              description="Rows included in the per-column sample list.")
    head_rows: int = Field(default=20, ge=0, le=1000,
                            description="Rows pandas reads to infer dtypes (no full file scan).")


def _value_repr(v: Any) -> Any:
    """JSON-friendly column sample. NaN -> None; everything else stringified up
    to a sane length so a wide cell doesn't blow the response size."""
    if pd.isna(v):
        return None
    s = str(v)
    return s if len(s) <= 200 else s[:200] + "…"


def _probe_csv(path: Path, sample_rows: int, head_rows: int) -> Dict[str, Any]:
    # nrows on read_csv reads a slice without scanning to EOF — perfect for
    # schema preview on a 100MB file. row_count below is computed separately.
    df_head = pd.read_csv(path, nrows=max(head_rows, sample_rows), encoding_errors="replace")
    columns: List[Dict[str, Any]] = []
    for col in df_head.columns:
        series = df_head[col]
        sample = [_value_repr(v) for v in series.head(sample_rows).tolist()]
        columns.append({
            "name": str(col),
            "dtype": str(series.dtype),
            "sample": sample,
            "non_null": int(series.notna().sum()),
            "null": int(series.isna().sum()),
        })

    # row_count: the cheap way is len(df) but that needs the whole file. As a
    # MVP compromise we count via a streaming line read — much faster than
    # parsing CSV and still bounded by file size, not column count. Subtract
    # one for the header row when present.
    try:
        with open(path, "rb") as f:
            row_count = sum(1 for _ in f) - 1
            if row_count < 0:
                row_count = 0
    except OSError as e:
        logger.warning(f"[probe] could not count rows of {path}: {e}")
        row_count = None

    return {
        "row_count": row_count,
        "column_count": len(df_head.columns),
        "columns": columns,
    }


@router.post("/probe")
def probe(req: ProbeRequest) -> Dict[str, Any]:
    p = Path(req.path)
    if not p.is_absolute():
        # Internal API contract is "absolute path" — Spring Boot must resolve.
        # Returning 400 surfaces the contract violation early instead of doing
        # a silent CWD-relative open.
        raise HTTPException(status_code=400, detail="path must be absolute")
    if not p.exists():
        raise HTTPException(status_code=404, detail=f"file not found: {req.path}")
    if not p.is_file():
        raise HTTPException(status_code=400, detail=f"not a regular file: {req.path}")

    suffix = p.suffix.lower()
    try:
        size = p.stat().st_size
    except OSError as e:
        raise HTTPException(status_code=500, detail=f"stat failed: {e}")

    base = {
        "path": str(p),
        "filename": p.name,
        "size_bytes": size,
        "extension": suffix,
    }

    if suffix in (".csv", ".tsv", ".txt"):
        try:
            schema = _probe_csv(p, req.sample_rows, req.head_rows)
        except Exception as e:  # noqa: BLE001
            logger.warning(f"[probe] csv parse failed for {p}: {e}")
            raise HTTPException(status_code=422, detail=f"failed to parse as CSV: {e}")
        base.update(schema)
        return base

    # MVP only handles CSV. Other formats get the metadata stub so the caller
    # can decide what to do (Spring Boot stores them but skills won't run).
    base.update({
        "row_count": None,
        "column_count": None,
        "columns": [],
        "warning": f"probe does not yet support extension '{suffix}'; "
                    f"file stored but schema unknown",
    })
    return base
