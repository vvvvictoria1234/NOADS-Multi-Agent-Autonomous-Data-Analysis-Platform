import { http } from './client';
import type { TokenResponse } from '@/types';

export const auth = {
  login: (username: string, password: string) =>
    http.post<TokenResponse>('/auth/login', { username, password }) as unknown as Promise<TokenResponse>,
  register: (username: string, password: string, displayName?: string) =>
    http.post<TokenResponse>('/auth/register', { username, password, displayName }) as unknown as Promise<TokenResponse>,
  defaultLogin: () =>
    http.post<TokenResponse>('/auth/default-login') as unknown as Promise<TokenResponse>,
};
