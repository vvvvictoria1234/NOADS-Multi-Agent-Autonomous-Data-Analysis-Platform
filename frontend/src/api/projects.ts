import { http } from './client';
import type { CreateProjectRequest, Project, UpdateProjectRequest } from '@/types';

export const projectsApi = {
  list: () => http.get<Project[]>('/projects') as unknown as Promise<Project[]>,
  get: (pid: number) => http.get<Project>(`/projects/${pid}`) as unknown as Promise<Project>,
  create: (body: CreateProjectRequest) =>
    http.post<Project>('/projects', body) as unknown as Promise<Project>,
  update: (pid: number, body: UpdateProjectRequest) =>
    http.patch<Project>(`/projects/${pid}`, body) as unknown as Promise<Project>,
  remove: (pid: number) => http.delete(`/projects/${pid}`) as unknown as Promise<void>,
};
