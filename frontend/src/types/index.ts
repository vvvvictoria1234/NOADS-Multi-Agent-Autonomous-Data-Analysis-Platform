/**
 * Wire types matching the Spring Boot DTOs (backend/src/main/java/com/noads/dto).
 *
 * Spring Boot's Jackson defaults to camelCase, so we keep the same casing here
 * rather than introducing a transform layer. Optional fields use `?` instead
 * of `| undefined` so JSON properties simply absent on the wire round-trip
 * cleanly.
 */

// ---- common -------------------------------------------------------------

export interface PageMeta {
  total: number;
  page: number;
  size: number;
}

// ---- auth ---------------------------------------------------------------

export interface TokenResponse {
  token: string;
  userId: number;
  username: string;
  displayName?: string;
}

// ---- project ------------------------------------------------------------

export interface Project {
  id: number;
  name: string;
  description?: string;
  domainHint?: string;
  createdAt: string;
  updatedAt: string;
  datasetCount?: number;
  sessionCount?: number;
  artifactCount?: number;
}

export interface CreateProjectRequest {
  name: string;
  description?: string;
  domainHint?: string;
}

export interface UpdateProjectRequest {
  name?: string;
  description?: string;
  domainHint?: string;
}

// ---- dataset ------------------------------------------------------------

export interface ColumnPreview {
  name: string;
  dtype: string;
  sample: unknown[];
  nonNull?: number;
  nullCount?: number;
}

export interface Dataset {
  id: number;
  projectId: number;
  logicalName: string;
  version: number;
  storagePath: string;
  sizeBytes: number;
  rowCount?: number;
  columnCount?: number;
  columns?: ColumnPreview[];
  contentHash?: string;
  uploadedAt: string;
  uploadedBy: number;
  sessionRefs?: number;
}

// ---- session ------------------------------------------------------------

export type SessionStatus =
  | 'CREATED'
  | 'QUEUED'
  | 'RUNNING'
  | 'WAITING_HIL'
  | 'COMPLETED'
  | 'FAILED'
  | 'CANCELLED';

export type ArtifactKind = 'REPORT' | 'CHART' | 'CODE' | 'DATA' | 'LOG';

export interface ArtifactSummary {
  id: number;
  sessionId: number;
  kind: ArtifactKind;
  logicalPath: string;
  mimeType?: string;
  sizeBytes?: number;
  createdAt: string;
}

export type HilStatus = 'PENDING' | 'ANSWERED' | 'TIMEOUT';

export interface HilSummary {
  id: number;
  checkpointNo: number;
  prompt: string;
  context: Record<string, unknown>;
  status: HilStatus;
  answer?: string;
  answeredAt?: string;
  createdAt: string;
}

export interface Session {
  id: number;
  projectId: number;
  userId: number;
  name: string;
  skillName: string;
  args: Record<string, unknown>;
  datasetId: number;
  status: SessionStatus;
  startedAt?: string;
  completedAt?: string;
  errorMessage?: string;
  pythonRunId?: string;
  parentSessionId?: number;
  tags?: string[];
  lastSummary?: string;
  createdAt: string;
  artifacts?: ArtifactSummary[];
  hilRequests?: HilSummary[];
}

export interface CreateSessionRequest {
  skillName: string;
  datasetId: number;
  name?: string;
  args?: Record<string, unknown>;
}

export interface CloneSessionRequest {
  datasetId?: number;
  args?: Record<string, unknown>;
}

// ---- skill catalog ------------------------------------------------------

export interface OutputContract {
  path: string;
  shape?: string;
}

export interface SkillSummary {
  name: string;
  description: string;
  argument_hint: string[];
  preconditions?: string[];
  outputs?: OutputContract[];
  agents_used?: string[];
  hil_checkpoints?: number[];
  step_count?: number;
}

export interface AgentSummary {
  name: string;
  role?: string;
  model: {
    provider?: string;
    name?: string;
    temperature?: number;
    max_iterations?: number;
  };
  tools: string[];
  write_scope?: string;
  can_call_agents?: string[];
}

// ---- SSE events ---------------------------------------------------------

// Loose union — Python emits new event kinds as we evolve skills.
export type SseEvent =
  | { type: 'run_start'; run_id: string; skill: string; args: string[]; output_root?: string }
  | { type: 'run_end'; status: 'ok'; summary?: string }
  | { type: 'run_error'; error: string; kind?: string }
  | { type: 'step_start'; skill: string; step: number; kind: string; header?: string }
  | { type: 'step_end'; skill: string; step: number; status: string; target?: number }
  | { type: 'agent_invoke'; agent: string; mode?: string; step?: number; outputs?: string[] }
  | { type: 'tool_call'; agent?: string; tool: string; args: Record<string, unknown>; seq?: number }
  | { type: 'tool_result'; agent?: string; tool: string; summary: string }
  | { type: 'tool_error'; agent?: string; tool: string; error: string }
  | { type: 'file_write'; agent?: string; path: string; exists?: boolean }
  | { type: 'hil_request'; step?: number; checkpoint?: number; prompt: string }
  | { type: 'hil_response'; step?: number; answer: string; note?: string }
  | { type: 'hil_resume_received'; checkpoint?: number; answer?: string }
  | { type: 'cancel_requested' }
  | { type: string; [key: string]: unknown };
