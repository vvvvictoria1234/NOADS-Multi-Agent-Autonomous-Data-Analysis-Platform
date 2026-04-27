<template>
  <div class="layout">
    <header class="layout-header">
      <div class="brand" @click="$router.push('/')">
        <span class="logo">NOADS</span>
        <span class="tagline">自动化数据分析</span>
      </div>
      <nav class="nav">
        <router-link to="/" class="nav-link">项目</router-link>
        <a class="nav-link" :href="docsUrl" target="_blank">文档</a>
      </nav>
      <div class="user-area">
        <el-dropdown trigger="click" @command="onCommand">
          <span class="avatar">
            {{ initials }}
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item disabled>
                {{ auth.user?.displayName || auth.user?.username || '匿名' }}
              </el-dropdown-item>
              <el-dropdown-item divided command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </header>

    <AppBreadcrumb v-if="breadcrumbs.length" :items="breadcrumbs" />

    <main class="layout-content">
      <router-view v-slot="{ Component }">
        <transition name="fade" mode="out-in">
          <component :is="Component" />
        </transition>
      </router-view>
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { useAuthStore } from '@/stores/auth';
import { useProjectStore } from '@/stores/project';
import AppBreadcrumb from '@/components/AppBreadcrumb.vue';

const auth = useAuthStore();
const router = useRouter();
const route = useRoute();
const projectStore = useProjectStore();

const docsUrl = '/api/v1/health';

const initials = computed(() => {
  const u = auth.user?.displayName || auth.user?.username || '?';
  return u.slice(0, 2).toUpperCase();
});

const breadcrumbs = computed(() => {
  const items: { label: string; to?: string }[] = [{ label: '首页', to: '/' }];
  const pid = Number(route.params.projectId);
  if (pid) {
    items.push({
      label: projectStore.byId(pid)?.name ?? `项目 ${pid}`,
      to: `/projects/${pid}`,
    });
  }
  if (route.name === 'NewSession') items.push({ label: '新建分析' });
  if (route.name === 'SessionRun') items.push({ label: '运行中会话' });
  if (route.name === 'SessionDetail') items.push({ label: '会话详情' });
  return items;
});

const projectIdInRoute = computed(() => Number(route.params.projectId) || null);

watch(
  projectIdInRoute,
  async (pid) => {
    if (pid && !projectStore.byId(pid)) {
      try {
        await projectStore.fetchOne(pid);
      } catch (_) {
        /* breadcrumb falls back to id */
      }
    }
  },
  { immediate: true },
);

onMounted(() => {
  if (projectStore.projects.length === 0) {
    projectStore.fetchAll().catch(() => {});
  }
});

function onCommand(cmd: string) {
  if (cmd === 'logout') {
    auth.logout();
    router.push('/login');
  }
}
</script>

<style scoped>
.layout {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}

.layout-header {
  height: 56px;
  flex: 0 0 56px;
  padding: 0 24px;
  background: #fff;
  border-bottom: 0.5px solid var(--noads-border);
  display: flex;
  align-items: center;
  gap: 32px;
  position: sticky;
  top: 0;
  z-index: 10;
}

.brand {
  display: flex;
  align-items: baseline;
  gap: 10px;
  cursor: pointer;
}

.logo {
  font-size: 18px;
  font-weight: 500;
  letter-spacing: 0.5px;
}

.tagline {
  font-size: 11px;
  color: var(--noads-fg-muted);
}

.nav {
  flex: 1;
  display: flex;
  gap: 22px;
}

.nav-link {
  color: var(--noads-fg-soft);
  text-decoration: none;
  font-size: 13px;
}

.nav-link.router-link-exact-active {
  color: var(--noads-fg);
  font-weight: 500;
}

.user-area .avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  border-radius: 50%;
  background: var(--noads-purple);
  color: #fff;
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
}

.layout-content {
  flex: 1;
  display: flex;
  flex-direction: column;
}
</style>
