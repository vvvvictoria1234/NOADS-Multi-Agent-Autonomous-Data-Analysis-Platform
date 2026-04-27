<template>
  <div class="page">
    <div class="header-row">
      <div>
        <h1 class="section-title">我的项目</h1>
        <div class="section-subtitle">
          {{ projectStore.total }} 个项目
          <span v-if="lastTouched"> · 最近活跃 {{ lastTouched }}</span>
        </div>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreate = true">新建项目</el-button>
    </div>

    <div v-if="projectStore.loading" class="state">
      <el-skeleton :rows="3" animated />
    </div>

    <EmptyState
      v-else-if="projectStore.projects.length === 0"
      title="还没有项目"
      hint="从上传一份数据开始吧"
      action="新建项目"
      @action="openCreate = true"
    />

    <div v-else class="grid">
      <ProjectCard
        v-for="p in projectStore.projects"
        :key="p.id"
        :project="p"
        @click="$router.push(`/projects/${p.id}`)"
        @rename="onRename(p)"
        @delete="onDelete(p)"
      />
    </div>

    <CreateProjectDialog v-model="openCreate" @created="onCreated" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { Plus } from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { useProjectStore } from '@/stores/project';
import { errorMessage } from '@/api';
import type { Project } from '@/types';
import ProjectCard from '@/components/ProjectCard.vue';
import CreateProjectDialog from '@/components/CreateProjectDialog.vue';
import EmptyState from '@/components/EmptyState.vue';

const projectStore = useProjectStore();
const router = useRouter();

const openCreate = ref(false);

onMounted(() => {
  projectStore.fetchAll().catch((err) => {
    ElMessage.error(errorMessage(err, '项目列表加载失败'));
  });
});

const lastTouched = computed(() => {
  if (!projectStore.projects.length) return '';
  const ts = projectStore.projects[0].updatedAt;
  if (!ts) return '';
  const diff = Date.now() - new Date(ts).getTime();
  const m = Math.floor(diff / 60_000);
  if (m < 1) return '刚刚';
  if (m < 60) return `${m} 分钟前`;
  const h = Math.floor(m / 60);
  if (h < 24) return `${h} 小时前`;
  const d = Math.floor(h / 24);
  return `${d} 天前`;
});

function onCreated(p: Project) {
  router.push(`/projects/${p.id}`);
}

async function onRename(p: Project) {
  const result = await ElMessageBox.prompt('新的项目名称', '重命名', {
    inputValue: p.name,
    inputValidator: (v) => (v && v.trim() ? true : '名称不能为空'),
  }).catch(() => null);
  if (!result) return;
  try {
    await projectStore.update(p.id, { name: (result.value as string).trim() });
    ElMessage.success('已更新');
  } catch (err) {
    ElMessage.error(errorMessage(err, '重命名失败'));
  }
}

async function onDelete(p: Project) {
  const ok = await ElMessageBox.confirm(
    `确认删除项目「${p.name}」？将一并删除其下的数据集和会话。`,
    '删除项目',
    { type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消' },
  ).catch(() => false);
  if (!ok) return;
  try {
    await projectStore.remove(p.id);
    ElMessage.success('已删除');
  } catch (err) {
    ElMessage.error(errorMessage(err, '删除失败'));
  }
}
</script>

<style scoped>
.header-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  margin-bottom: 24px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
}

.state {
  padding: 32px;
}
</style>
