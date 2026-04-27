import { createRouter, createWebHistory, RouteRecordRaw } from 'vue-router';
import { useAuthStore } from '@/stores/auth';

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/LoginView.vue'),
    meta: { public: true },
  },
  {
    path: '/',
    component: () => import('@/layouts/AppLayout.vue'),
    meta: { requiresAuth: true },
    children: [
      {
        path: '',
        name: 'Dashboard',
        component: () => import('@/views/DashboardView.vue'),
      },
      {
        path: 'projects/:projectId',
        name: 'ProjectView',
        component: () => import('@/views/ProjectView.vue'),
        props: true,
        children: [
          { path: '', redirect: (to) => ({ name: 'ProjectDatasets', params: to.params }) },
          {
            path: 'datasets',
            name: 'ProjectDatasets',
            component: () => import('@/components/DatasetPanel.vue'),
            props: true,
          },
          {
            path: 'sessions',
            name: 'ProjectSessions',
            component: () => import('@/components/SessionList.vue'),
            props: true,
          },
          {
            path: 'artifacts',
            name: 'ProjectArtifacts',
            component: () => import('@/components/ProjectArtifactsPanel.vue'),
            props: true,
          },
        ],
      },
      {
        path: 'projects/:projectId/sessions/new',
        name: 'NewSession',
        component: () => import('@/views/NewSessionView.vue'),
        props: true,
      },
      {
        path: 'sessions/:sessionId/run',
        name: 'SessionRun',
        component: () => import('@/views/SessionRunView.vue'),
        props: true,
      },
      {
        path: 'sessions/:sessionId',
        name: 'SessionDetail',
        component: () => import('@/views/SessionDetailView.vue'),
        props: true,
      },
    ],
  },
  // 404 fallback — anything unmatched goes home.
  { path: '/:pathMatch(.*)*', redirect: '/' },
];

const router = createRouter({
  history: createWebHistory(),
  routes,
});

router.beforeEach((to) => {
  if (to.meta.public) return true;
  const auth = useAuthStore();
  if (!auth.isAuthenticated) {
    return { name: 'Login', query: { next: to.fullPath } };
  }
  return true;
});

export default router;
