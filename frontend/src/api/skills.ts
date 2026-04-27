import { http } from './client';
import type { AgentSummary, SkillSummary } from '@/types';

export const skillsApi = {
  list: () => http.get<SkillSummary[]>('/skills') as unknown as Promise<SkillSummary[]>,
  get: (name: string) =>
    http.get<SkillSummary>(`/skills/${name}`) as unknown as Promise<SkillSummary>,
  agents: () => http.get<AgentSummary[]>('/agents') as unknown as Promise<AgentSummary[]>,
};
