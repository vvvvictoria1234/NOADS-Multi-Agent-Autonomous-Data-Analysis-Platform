import { http } from './client';
import type { Dataset } from '@/types';

export const datasetsApi = {
  listForProject: (pid: number) =>
    http.get<Dataset[]>(`/projects/${pid}/datasets`) as unknown as Promise<Dataset[]>,
  get: (did: number) =>
    http.get<Dataset>(`/datasets/${did}`) as unknown as Promise<Dataset>,
  upload: (pid: number, file: File, onProgress?: (pct: number) => void) => {
    const fd = new FormData();
    fd.append('file', file, file.name);
    return http.post<Dataset>(`/projects/${pid}/datasets`, fd, {
      headers: { 'Content-Type': 'multipart/form-data' },
      onUploadProgress: (e) => {
        if (onProgress && e.total) onProgress(Math.round((e.loaded * 100) / e.total));
      },
      // Big CSVs may take a while to probe — extend the per-call timeout.
      timeout: 120_000,
    }) as unknown as Promise<Dataset>;
  },
  contentUrl: (did: number) => `/api/v1/datasets/${did}/content`,
};
