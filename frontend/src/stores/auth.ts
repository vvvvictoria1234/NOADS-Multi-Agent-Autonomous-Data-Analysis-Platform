import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import { auth as authApi } from '@/api';
import type { TokenResponse } from '@/types';

const TOKEN_KEY = 'noads_token';
const USER_KEY = 'noads_user';

interface PersistedUser {
  userId: number;
  username: string;
  displayName?: string;
}

function loadUser(): PersistedUser | null {
  try {
    const raw = localStorage.getItem(USER_KEY);
    return raw ? (JSON.parse(raw) as PersistedUser) : null;
  } catch {
    return null;
  }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(localStorage.getItem(TOKEN_KEY));
  const user = ref<PersistedUser | null>(loadUser());

  const isAuthenticated = computed(() => !!token.value);

  function persist(t: TokenResponse) {
    token.value = t.token;
    user.value = { userId: t.userId, username: t.username, displayName: t.displayName };
    localStorage.setItem(TOKEN_KEY, t.token);
    localStorage.setItem(USER_KEY, JSON.stringify(user.value));
    // SSE EventSource can't carry a custom Authorization header — set a
    // companion cookie so /events authenticates through JwtAuthFilter's
    // cookie path (see SecurityConfig + JwtAuthFilter).
    document.cookie = `noads_token=${t.token}; Path=/; SameSite=Lax`;
  }

  async function login(username: string, password: string) {
    persist(await authApi.login(username, password));
  }

  async function defaultLogin() {
    persist(await authApi.defaultLogin());
  }

  async function register(username: string, password: string, displayName?: string) {
    persist(await authApi.register(username, password, displayName));
  }

  function logout() {
    token.value = null;
    user.value = null;
    localStorage.removeItem(TOKEN_KEY);
    localStorage.removeItem(USER_KEY);
    document.cookie = 'noads_token=; Path=/; Max-Age=0';
  }

  return { token, user, isAuthenticated, login, defaultLogin, register, logout };
});
