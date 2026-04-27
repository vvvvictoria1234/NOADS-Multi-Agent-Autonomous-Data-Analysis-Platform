# NOADS

A natural-language data analysis agent. Upload a CSV, ask a question in plain
language, and a small team of LLM agents will inspect, analyze, visualize, and
write up the answer for you — with human-in-the-loop checkpoints when the plan
is ambiguous.

> Status: personal project / MVP. Pieces work end-to-end on a single machine,
> but the surface is not stable and there is no public hosted demo.

---

## What's inside

NOADS is a 3-tier app:

```
┌──────────────┐    HTTPS/REST + SSE    ┌──────────────────┐    HTTP    ┌────────────────┐
│  Vue 3 SPA   │ ─────────────────────► │ Spring Boot      │ ─────────► │ FastAPI engine │
│  (frontend/) │                        │ gateway          │            │ (python/)      │
│  port 5173   │ ◄──── SSE stream ───── │ (backend/)       │ ◄──── SSE  │ port 8001      │
└──────────────┘                        │ port 8080        │            └───────┬────────┘
                                        └──────┬───────────┘                    │
                                               │                                ▼
                                               ▼                          DashScope (Qwen)
                                        SQLite / PostgreSQL                + tools
                                        + local file storage
```

- **frontend/** — Vue 3 + Vite + TypeScript + Element Plus + Pinia. Login,
  project/dataset management, session wizard, live SSE run view, artifact
  browser.
- **backend/** — Spring Boot 3 gateway. Owns Project / Dataset / Session /
  Artifact identity, JWT auth, file storage layout, SSE proxy, HIL routing.
  SQLite in dev, PostgreSQL in prod.
- **python/** — FastAPI service that hosts the actual agent runtime. Four
  specialized agents (`analyst`, `coder`, `visualizer`, `writer`) selected by
  intent routing, plus a skill catalog (`analyze`, `visualize`, `report`,
  `hypothesis`, `inspect`, `quality`, `do-all`, `generate`). Talks to Qwen via
  Alibaba's DashScope OpenAI-compatible endpoint.

Each agent run gets a session-scoped output tree:

```
analysis/   ← analyst writes
charts/     ← visualizer writes
code/       ← coder writes
reports/    ← writer writes
```

---

## Prerequisites

| Tool | Version | Why |
|---|---|---|
| JDK | 17+ | Spring Boot backend |
| Maven | 3.9+ | backend build |
| Node.js | 18+ | frontend build |
| Python | 3.11+ | agent engine |
| DashScope API key | — | Qwen LLM access |

Get a DashScope key at <https://dashscope.console.aliyun.com/>. The free tier
is enough to try the project out.

---

## Quick start

Three terminals. Start them in order:

### 1. Python agent engine

```bash
cd python
python -m venv .venv && source .venv/bin/activate    # Windows: .venv\Scripts\activate
pip install -r requirements.txt

cp .env.example .env
# edit .env — at minimum set DASHSCOPE_API_KEY

uvicorn api:app --host 127.0.0.1 --port 8001
```

Quick check:

```bash
curl http://127.0.0.1:8001/health
# {"status":"ok","qwen_key_set":true}
```

### 2. Spring Boot gateway

```bash
cd backend
mvn spring-boot:run
```

Health check (also probes the Python engine):

```bash
curl http://127.0.0.1:8080/api/v1/health
```

### 3. Vue frontend

```bash
cd frontend
npm install
npm run dev
```

Open <http://127.0.0.1:5173>. MVP runs in single-user mode — login is
auto-handled, no registration needed.

---

## Configuration

All three layers ship with sensible local defaults; you only need to set the
DashScope key. Environment variables that matter most:

| Variable | Layer | Default | Purpose |
|---|---|---|---|
| `DASHSCOPE_API_KEY` | python | — | **Required.** Qwen access. |
| `DASHSCOPE_BASE_URL` | python | DashScope OpenAI-compat URL | Override for proxies. |
| `NOADS_PYTHON_URL` | backend | `http://127.0.0.1:8001` | Where the gateway finds the engine. |
| `NOADS_STORAGE_ROOT` | backend | `./storage` | Dataset uploads + session outputs. |
| `NOADS_JWT_SECRET` | backend | dev secret | **Override before any non-local deploy.** |
| `NOADS_SINGLE_USER` | backend | `true` | Set `false` to enable real login/registration. |
| `SPRING_PROFILES_ACTIVE` | backend | `dev` | Use `prod` to switch SQLite → PostgreSQL. |
| `VITE_BACKEND_URL` | frontend | `http://127.0.0.1:8080` | Dev-server proxy target for `/api/*`. |

See [`backend/README.md`](backend/README.md) and [`frontend/README.md`](frontend/README.md)
for the full per-layer reference.

---

## Repository layout

```
NOADS/
├── backend/              Spring Boot gateway (Java 17)
│   ├── src/main/java/com/noads/   controllers, services, entities, JWT
│   └── src/main/resources/        application.yml + dev/prod profiles
├── frontend/             Vue 3 SPA
│   └── src/              views, components, stores, api clients
├── python/               FastAPI engine + agent runtime
│   ├── api.py            FastAPI app entry
│   ├── main.py           CLI entry (alternative to API)
│   ├── src/
│   │   ├── api/          HTTP routers (sessions, run, probe, …)
│   │   ├── core/         agent factory, skill loader, workflow, HIL
│   │   ├── llm/          Qwen client
│   │   └── tools/        file edit, code exec, internet, validators
│   └── config/           agent definitions + skill prompts (markdown)
└── README.md             this file
```

---

## License

Not yet released under an open-source license. If you'd like to use any part
of this, please open an issue first.
