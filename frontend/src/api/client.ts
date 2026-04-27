import axios, { AxiosError, AxiosResponse } from 'axios';
import { ElMessage } from 'element-plus';

/**
 * Single axios instance for all REST calls.
 *
 * - Vite proxies /api to Spring Boot in dev (vite.config.ts), so the same
 *   relative path works in production behind nginx.
 * - Auth header is read fresh per-request via the interceptor; the auth
 *   store mutations propagate without restarts.
 * - 401 triggers an in-place logout (auth store cleared, redirected by router
 *   guard on the next navigation).
 */
export const http = axios.create({
  baseURL: '/api/v1',
  timeout: 30_000,
  withCredentials: true,
});

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('noads_token');
  if (token) {
    config.headers = config.headers ?? {};
    (config.headers as Record<string, string>).Authorization = `Bearer ${token}`;
  }
  return config;
});

http.interceptors.response.use(
  // Convention: callers receive the response body directly. Error path keeps
  // the AxiosError so handlers can read status / response body if they want.
  <T,>(res: AxiosResponse<T>) => res.data as unknown as T,
  (error: AxiosError) => {
    const status = error.response?.status;
    if (status === 401) {
      localStorage.removeItem('noads_token');
      localStorage.removeItem('noads_user');
      // Avoid a redirect loop if we're already on /login.
      if (window.location.pathname !== '/login') {
        window.location.href = '/login';
      }
    } else if (status === 403) {
      ElMessage.warning('当前账号无权执行此操作');
    } else if (status && status >= 500) {
      ElMessage.error('服务器异常，请稍后重试');
    } else if (error.code === 'ERR_NETWORK') {
      ElMessage.error('网络连接异常，请检查后端是否启动');
    }
    return Promise.reject(error);
  },
);

/**
 * Pull a human-readable error message from an axios error.
 * The backend's GlobalExceptionHandler returns `{ message: "..." }`.
 */
export function errorMessage(err: unknown, fallback = '请求失败'): string {
  if (axios.isAxiosError(err)) {
    const data = err.response?.data as { message?: string; error?: string } | undefined;
    return data?.message || data?.error || err.message || fallback;
  }
  if (err instanceof Error) return err.message;
  return fallback;
}
