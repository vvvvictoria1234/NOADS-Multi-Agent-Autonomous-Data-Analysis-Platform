# NOADS Frontend (Vue 3)

Phase 4 — browser layer over the Spring Boot gateway.

## Quick start

```bash
# Backend stack must be up first
# Terminal 1: cd python && uvicorn api:app --port 8001
# Terminal 2: cd backend && mvn spring-boot:run

# Terminal 3
npm install
npm run dev          # http://127.0.0.1:5173
```

The dev server proxies `/api/*` to Spring Boot at `http://127.0.0.1:8080`
(configurable via `VITE_BACKEND_URL`). For production, build and serve the
generated `dist/` behind nginx with the same `/api` route forwarded to the
gateway.

## Stack

- Vue 3 (Composition API) + TypeScript
- Vite 5 build / dev server
- Pinia for state, Vue Router 4 for routing
- Element Plus UI + icons
- markdown-it + highlight.js for report rendering
- axios for REST, native EventSource for SSE

## Layout

```
src/
├── main.ts               # bootstrap
├── App.vue               # root
├── router/               # routes + auth guard (/login redirect)
├── layouts/AppLayout.vue # header + breadcrumb shell
├── views/                # one Vue per page (Login, Dashboard, ProjectView, ...)
├── components/           # shared widgets (DatasetPanel, SessionList, ArtifactViewer, ...)
├── composables/
│   └── useSseStream.ts   # EventSource lifecycle + retry/backoff
├── stores/               # Pinia: auth, project, dataset, sessionRun, skillCatalog
├── api/                  # typed REST clients matching backend DTOs
├── types/                # wire shapes (matches Spring Boot Jackson casing)
└── styles/main.css       # design tokens + utility classes
```

## Page flow

```
/login                                       MVP auto-attempts default-login
  ↓
/                                            Dashboard: project list + create
  ↓
/projects/:projectId                         3 tabs (datasets | sessions | artifacts)
  ↓
/projects/:projectId/sessions/new            3-step wizard (?cloneFrom=:id supported)
  ↓
/sessions/:sessionId/run                     live SSE + HIL prompts + cancel
  ↓
/sessions/:sessionId                         metadata + artifact grid + bundle ZIP
```

## Type-check / build

```bash
npm run type-check    # vue-tsc --noEmit
npm run build         # vue-tsc -b && vite build → dist/
npm run preview       # serve dist locally
```
