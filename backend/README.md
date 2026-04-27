# NOADS Backend (Spring Boot Gateway)

Phase 3 service — sits between the Vue frontend and the Python AI engine.
Owns Project / Dataset / Session / Artifact identity, JWT auth, file uploads,
SSE proxy, and HIL coordination.

See [`plan.md`](../plan.md) §3 for the full architecture and
[`business-layer.md`](../business-layer.md) §5 for the API contract.

## Quick start

```bash
# Start the Python engine first (separate terminal)
cd ../python
uvicorn api:app --host 127.0.0.1 --port 8001

# In this directory
mvn spring-boot:run
```

Default ports: backend on `:8080`, Python on `:8001`. Health check:

```bash
curl http://127.0.0.1:8080/api/v1/health
```

## Configuration

All configuration lives in [`application.yml`](src/main/resources/application.yml).
Override via environment variables (uppercased, dotted-to-underscored):

| Variable | Default | Purpose |
|---|---|---|
| `NOADS_PYTHON_URL` | `http://127.0.0.1:8001` | Python FastAPI base URL |
| `NOADS_STORAGE_ROOT` | `./storage` | Where datasets and session outputs live |
| `NOADS_SINGLE_USER` | `true` | Disable login UI; auto-resolve user_id=1 |
| `NOADS_JWT_SECRET` | dev secret | Override before any non-local deployment |
| `NOADS_DB_PATH` | `./noads-dev.db` | SQLite file path (dev profile) |
| `SPRING_PROFILES_ACTIVE` | `dev` | Use `prod` for PostgreSQL |

## Endpoint map

Mirrors `business-layer.md` §5.2:

```
Auth
  POST   /api/v1/auth/login
  POST   /api/v1/auth/register
  POST   /api/v1/auth/default-login          # MVP single-user shortcut

Projects
  POST   /api/v1/projects                    create
  GET    /api/v1/projects                    list (current user)
  GET    /api/v1/projects/{pid}              detail
  PATCH  /api/v1/projects/{pid}              rename / re-describe
  DELETE /api/v1/projects/{pid}              soft-delete

Datasets
  POST   /api/v1/projects/{pid}/datasets     multipart upload
  GET    /api/v1/projects/{pid}/datasets     list versions for project
  GET    /api/v1/datasets/{did}              detail (incl. schema preview)
  GET    /api/v1/datasets/{did}/content      download original

Sessions
  POST   /api/v1/projects/{pid}/sessions     create (CREATED)
  GET    /api/v1/projects/{pid}/sessions     list
  GET    /api/v1/sessions/{sid}              detail (artifacts + HIL history)
  PATCH  /api/v1/sessions/{sid}              rename / tag
  DELETE /api/v1/sessions/{sid}              soft-delete (must not be active)
  POST   /api/v1/sessions/{sid}/clone        new CREATED with parent linkage

Execution
  POST   /api/v1/sessions/{sid}/run          kick off (non-blocking)
  GET    /api/v1/sessions/{sid}/events       SSE stream
  POST   /api/v1/sessions/{sid}/hil/{hid}    answer a HIL checkpoint
  POST   /api/v1/sessions/{sid}/cancel       request cancellation

Artifacts
  GET    /api/v1/sessions/{sid}/artifacts    list
  GET    /api/v1/sessions/{sid}/bundle       streamed ZIP
  GET    /api/v1/artifacts/{aid}             metadata
  GET    /api/v1/artifacts/{aid}/content     file (preview/download)
  GET    /api/v1/projects/{pid}/artifacts    cross-session list

Catalog (proxies Python; cached 60s)
  GET    /api/v1/skills
  GET    /api/v1/skills/{name}
  GET    /api/v1/agents

Health
  GET    /api/v1/health                      this service + Python probe
```

## Security model

- Stateless JWT, HS256, 12h TTL.
- `Authorization: Bearer <token>` for REST.
- Cookie `noads_token` for SSE consumers (browsers can't set headers on
  `EventSource`).
- MVP single-user mode: requests auto-resolve to `user_id=1` without JWT;
  endpoint surface is unchanged. Flip `noads.security.single-user=false`
  to require real login.

## Storage layout

```
{noads.storage.root}/
├── datasets/
│   └── {project_id}/
│       └── {dataset_id}/
│           └── {logical_name}        ← bytes uploaded by user
└── sessions/
    └── {session_id}/                 ← Python chdirs here per /internal/run
        ├── analysis/                 ← analyst writes
        ├── charts/                   ← visualizer writes
        ├── code/                     ← coder writes
        └── reports/                  ← writer writes
```

Spring Boot owns the layout; Python only receives absolute paths and never
needs to know the User/Project identity (per business-layer §7.3).

## Python contract

What this gateway calls on the engine (`http://127.0.0.1:8001`):

```
POST  /internal/probe                         schema preview for upload
POST  /internal/run                           start a run, returns SSE
POST  /internal/runs/{run_id}/resume          push HIL answer
POST  /internal/runs/{run_id}/cancel          request cancellation
GET   /internal/runs/{run_id}/status          best-effort liveness check
```

Run requests carry `output_root` (absolute) so Python can `chdir` into the
session-scoped tree without learning Project/User semantics.

## Build / test

```bash
mvn clean compile         # type-check
mvn spring-boot:run       # local dev
mvn package -DskipTests   # produce target/noads-backend.jar
```

The dev profile uses SQLite (zero config). Switch to PostgreSQL via
`-Dspring.profiles.active=prod` plus the `NOADS_DB_*` env vars.
