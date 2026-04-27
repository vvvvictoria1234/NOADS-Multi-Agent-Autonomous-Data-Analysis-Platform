"""FastAPI layer (Phase 2 / Milestone 6).

Wraps the skill runner with REST + SSE so a Spring Boot gateway (Phase 3) and
later a Vue frontend (Phase 4) can drive analyses over HTTP. Phase 1's CLI
entry (`main.py`) keeps working unchanged — this layer is additive.
"""
