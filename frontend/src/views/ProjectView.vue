<template>
  <div class="page">
    <div class="header">
      <div class="title-row">
        <div>
          <h1 class="section-title">{{ project?.name || '加载中...' }}</h1>
          <div class="section-subtitle">
            <span v-if="project?.description">{{ project.description }} · </span>
            <span v-if="project">创建于 {{ formatDate(project.createdAt) }}</span>
          </div>
        </div>
        <div class="actions">
          <el-button :icon="Edit" @click="onRename" :disabled="!project">编辑</el-button>
          <el-button type="primary" :icon="Plus" @click="goNewSession" :disabled="!project">
            新建分析
          </el-button>
        </div>
      </div>

      <el-tabs v-model="activeTab" class="tabs" @tab-change="onTabChange">
        <el-tab-pane label="数据集" name="datasets" />
        <el-tab-pane label="会话" name="sessions" />
        <el-tab-pane label="产物" name="artifacts" />
      </el-tabs>
    </div>

    <router-view :project-id="Number(projectId)" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { Edit, Plus } from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { useProjectStore } from '@/stores/project';
import { errorMessage } from '@/api';

const props = defineProps<{ projectId: string }>();

const projectStore = useProjectStore();
const router = useRouter();
const route = useRoute();

const project = computed(() => projectStore.byId(Number(props.projectId)));
const activeTab = ref(deriveTab());

function deriveTab(): string {
  const n = String(route.name || '');
  if (n === 'ProjectSessions') return 'sessions';
  if (n === 'ProjectArtifacts') return 'artifacts';
  return 'datasets';
}

watch(() => route.name, () => (activeTab.value = deriveTab()));

onMounted(async () => {
  try {
    await projectStore.fetchOne(Number(props.projectId));
  } catch (err) {
    ElMessage.error(errorMessage(err, '项目加载失败'));
  }
});

function onTabChange(name: string | number) {
  router.push({
    name:
      name === 'sessions'
        ? 'ProjectSessions'
        : name === 'artifacts'
        ? 'ProjectArtifacts'
        : 'ProjectDatasets',
    params: { projectId: props.projectId },
  });
}

function goNewSession() {
  router.push(`/projects/${props.projectId}/sessions/new`);
}

async function onRename() {
  if (!project.value) return;
  const result = await ElMessageBox.prompt('新的项目名称', '编辑', {
    inputValue: project.value.name,
    inputValidator: (v) => (v && v.trim() ? true : '名称不能为空'),
  }).catch(() => null);
  if (!result) return;
  try {
    await projectStore.update(project.value.id, { name: (result.value as string).trim() });
    ElMessage.success('已更新');
  } catch (err) {
    ElMessage.error(errorMessage(err, '更新失败'));
  }
}

function formatDate(s?: string) {
  if (!s) return '';
  return new Date(s).toLocaleDateString('zh-CN');
}
</script>

<style scoped>
.header {
  margin-bottom: 8px;
}

.title-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.actions {
  display: flex;
  gap: 8px;
}

.tabs :deep(.el-tabs__nav-wrap::after) {
  background-color: var(--noads-border);
}
</style>
