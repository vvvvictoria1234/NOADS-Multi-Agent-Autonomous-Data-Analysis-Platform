import { http } from './client';
import type { ArtifactSummary } from '@/types';

export const artifactsApi = {
  listForSession: (sid: number) =>
    http.get<ArtifactSummary[]>(`/sessions/${sid}/artifacts`) as unknown as Promise<ArtifactSummary[]>,
  listForProject: (pid: number) =>
    http.get<ArtifactSummary[]>(`/projects/${pid}/artifacts`) as unknown as Promise<ArtifactSummary[]>,
  get: (aid: number) =>
    http.get<ArtifactSummary>(`/artifacts/${aid}`) as unknown as Promise<ArtifactSummary>,
  contentUrl: (aid: number) => `/api/v1/artifacts/${aid}/content`,
  textContent: (aid: number) =>
    http.get<string>(`/artifacts/${aid}/content`, {
      responseType: 'text',
      transformResponse: [(d) => d as string],
    }) as unknown as Promise<string>,
};
