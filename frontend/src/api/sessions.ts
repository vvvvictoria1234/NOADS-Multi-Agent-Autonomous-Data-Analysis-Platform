import { http } from './client';
import type {
  CloneSessionRequest,
  CreateSessionRequest,
  Session,
} from '@/types';

interface RunResponse {
  session_id: number;
  run_id: string;
  events_url: string;
}

export const sessionsApi = {
  listForProject: (pid: number) =>
    http.get<Session[]>(`/projects/${pid}/sessions`) as unknown as Promise<Session[]>,
  get: (sid: number) => http.get<Session>(`/sessions/${sid}`) as unknown as Promise<Session>,
  create: (pid: number, body: CreateSessionRequest) =>
    http.post<Session>(`/projects/${pid}/sessions`, body) as unknown as Promise<Session>,
  update: (sid: number, body: { name?: string; tags?: string[] }) =>
    http.patch<Session>(`/sessions/${sid}`, body) as unknown as Promise<Session>,
  remove: (sid: number) => http.delete(`/sessions/${sid}`) as unknown as Promise<void>,
  clone: (sid: number, body: CloneSessionRequest) =>
    http.post<Session>(`/sessions/${sid}/clone`, body) as unknown as Promise<Session>,
  run: (sid: number) =>
    http.post<RunResponse>(`/sessions/${sid}/run`) as unknown as Promise<RunResponse>,
  cancel: (sid: number) =>
    http.post<void>(`/sessions/${sid}/cancel`) as unknown as Promise<void>,
  answerHil: (sid: number, hid: number, answer: string) =>
    http.post<void>(`/sessions/${sid}/hil/${hid}`, { answer }) as unknown as Promise<void>,
  // SSE — return URL, the composable does the EventSource subscribe.
  eventsUrl: (sid: number) => `/api/v1/sessions/${sid}/events`,
  bundleUrl: (sid: number) => `/api/v1/sessions/${sid}/bundle`,
};
