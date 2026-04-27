import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import type { ArtifactSummary, HilSummary, Session, SessionStatus, SseEvent } from '@/types';

/**
 * State machine for a single live SessionRunView.
 *
 * Other stores wrap REST cache; this one mutates from a high-frequency event
 * stream and drives most of the page's UI. Keep transitions small + obvious
 * so the markup can rely on pure derivations.
 */

export interface StepEntry {
  number: number;
  kind: string;
  skill?: string;
  header?: string;
  status: 'running' | 'completed' | 'failed' | 'looped' | 'pending';
  startedAt: number;
  completedAt?: number;
  events: SseEvent[];
}

export const useSessionRunStore = defineStore('sessionRun', () => {
  const session = ref<Session | null>(null);
  const status = ref<SessionStatus>('CREATED');
  const steps = ref<Record<number, StepEntry>>({});
  const stepOrder = ref<number[]>([]);
  const currentStep = ref<number | null>(null);
  const pendingHil = ref<HilSummary | null>(null);
  const fileWrites = ref<string[]>([]);
  const summary = ref<string | null>(null);
  const error = ref<string | null>(null);

  function bind(s: Session) {
    session.value = s;
    status.value = s.status;
    pendingHil.value = (s.hilRequests ?? []).find((h) => h.status === 'PENDING') ?? null;
    summary.value = s.lastSummary ?? null;
    error.value = s.errorMessage ?? null;
  }

  function reset() {
    session.value = null;
    status.value = 'CREATED';
    steps.value = {};
    stepOrder.value = [];
    currentStep.value = null;
    pendingHil.value = null;
    fileWrites.value = [];
    summary.value = null;
    error.value = null;
  }

  function ensureStep(n: number, kind: string, skill?: string, header?: string): StepEntry {
    const existing = steps.value[n];
    if (existing) return existing;
    const entry: StepEntry = {
      number: n,
      kind,
      skill,
      header,
      status: 'pending',
      startedAt: Date.now(),
      events: [],
    };
    steps.value[n] = entry;
    stepOrder.value.push(n);
    return entry;
  }

  function pushEvent(n: number, e: SseEvent) {
    const step = steps.value[n];
    if (step) step.events.push(e);
  }

  function handleEvent(e: SseEvent) {
    switch (e.type) {
      case 'run_start':
        status.value = 'RUNNING';
        break;

      case 'step_start': {
        const ev = e as Extract<SseEvent, { type: 'step_start' }>;
        const entry = ensureStep(ev.step, ev.kind, ev.skill, ev.header);
        entry.status = 'running';
        entry.startedAt = Date.now();
        currentStep.value = ev.step;
        break;
      }

      case 'step_end': {
        const ev = e as Extract<SseEvent, { type: 'step_end' }>;
        const entry = steps.value[ev.step];
        if (entry) {
          entry.status =
            ev.status === 'success'
              ? 'completed'
              : ev.status === 'loop'
              ? 'looped'
              : 'failed';
          entry.completedAt = Date.now();
        }
        break;
      }

      case 'agent_invoke':
      case 'tool_call':
      case 'tool_result':
      case 'tool_error':
        if (currentStep.value != null) pushEvent(currentStep.value, e);
        break;

      case 'file_write': {
        const ev = e as Extract<SseEvent, { type: 'file_write' }>;
        if (ev.path && !fileWrites.value.includes(ev.path)) {
          fileWrites.value.push(ev.path);
        }
        if (currentStep.value != null) pushEvent(currentStep.value, e);
        break;
      }

      case 'hil_request': {
        const ev = e as Extract<SseEvent, { type: 'hil_request' }>;
        const checkpoint = ev.checkpoint ?? ev.step ?? 0;
        // Don't fabricate an id — we'll trust the upcoming session refresh
        // to provide the persisted HilRequest.id; until then placeholder = -1.
        pendingHil.value = {
          id: -1,
          checkpointNo: checkpoint,
          prompt: ev.prompt,
          context: {},
          status: 'PENDING',
          createdAt: new Date().toISOString(),
        };
        status.value = 'WAITING_HIL';
        break;
      }

      case 'hil_response':
      case 'hil_resume_received':
        pendingHil.value = null;
        status.value = 'RUNNING';
        break;

      case 'cancel_requested':
        status.value = 'CANCELLED';
        break;

      case 'run_end': {
        const ev = e as Extract<SseEvent, { type: 'run_end' }>;
        status.value = 'COMPLETED';
        summary.value = ev.summary ?? null;
        break;
      }

      case 'run_error': {
        const ev = e as Extract<SseEvent, { type: 'run_error' }>;
        status.value = ev.kind === 'cancelled' ? 'CANCELLED' : 'FAILED';
        error.value = ev.error ?? '未知错误';
        break;
      }
    }
  }

  function adoptArtifacts(list: ArtifactSummary[]) {
    fileWrites.value = list.map((a) => a.logicalPath);
  }

  const isTerminal = computed(
    () => status.value === 'COMPLETED' || status.value === 'FAILED' || status.value === 'CANCELLED',
  );

  const stepList = computed(() => stepOrder.value.map((n) => steps.value[n]).filter(Boolean));

  return {
    session,
    status,
    steps,
    stepOrder,
    stepList,
    currentStep,
    pendingHil,
    fileWrites,
    summary,
    error,
    isTerminal,
    bind,
    reset,
    handleEvent,
    adoptArtifacts,
  };
});
