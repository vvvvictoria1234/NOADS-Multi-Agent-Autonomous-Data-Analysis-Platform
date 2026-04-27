<template>
  <div class="panel">
    <div class="bar">
      <el-select v-model="statusFilter" placeholder="状态" clearable size="small" style="width: 120px">
        <el-option label="全部" value="" />
        <el-option v-for="s in STATUS_OPTIONS" :key="s.value" :value="s.value" :label="s.label" />
      </el-select>
      <el-select v-model="skillFilter" placeholder="Skill" clearable size="small" style="width: 140px">
        <el-option label="全部" value="" />
        <el-option v-for="n in skillNames" :key="n" :value="n" :label="`/${n}`" />
      </el-select>
      <el-input
        v-model="searchKeyword"
        placeholder="搜索会话名"
        size="small"
        style="width: 200px"
        clearable
        :prefix-icon="Search"
      />
    </div>

    <div v-if="loading" class="state"><el-skeleton :rows="3" animated /></div>

    <EmptyState
      v-else-if="filtered.length === 0 && sessions.length === 0"
      title="项目还没有会话"
      hint="选一份数据 + 一个 Skill 开始第一次分析"
      action="新建分析"
      @action="$router.push(`/projects/${projectId}/sessions/new`)"
    />

    <EmptyState
      v-else-if="filtered.length === 0"
      title="没有匹配的会话"
      hint="调整筛选条件试试"
    />

    <div v-else class="list">
      <SessionListItem
        v-for="s in filtered"
        :key="s.id"
        :session="s"
        @open="onOpen(s)"
        @cancel="onCancel(s)"
        @clone="onClone(s)"
        @delete="onDelete(s)"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { Search } from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { sessionsApi, errorMessage } from '@/api';
import type { Session, SessionStatus } from '@/types';
import SessionListItem from './SessionListItem.vue';
import EmptyState from './EmptyState.vue';

const props = defineProps<{ projectId: string | number }>();
const router = useRouter();

const sessions = ref<Session[]>([]);
const loading = ref(false);
const statusFilter = ref<SessionStatus | ''>('');
const skillFilter = ref<string>('');
const searchKeyword = ref<string>('');

const STATUS_OPTIONS: { label: string; value: SessionStatus }[] = [
  { label: '运行中', value: 'RUNNING' },
  { label: '等待确认', value: 'WAITING_HIL' },
  { label: '已完成', value: 'COMPLETED' },
  { label: '失败', value: 'FAILED' },
  { label: '已取消', value: 'CANCELLED' },
  { label: '未开始', value: 'CREATED' },
];

onMounted(load);

async function load() {
  loading.value = true;
  try {
    sessions.value = await sessionsApi.listForProject(Number(props.projectId));
  } catch (err) {
    ElMessage.error(errorMessage(err, '会话列表加载失败'));
  } finally {
    loading.value = false;
  }
}

const skillNames = computed(() => {
  const set = new Set<string>();
  sessions.value.forEach((s) => set.add(s.skillName));
  return Array.from(set).sort();
});

const filtered = computed(() => {
  return sessions.value.filter((s) => {
    if (statusFilter.value && s.status !== statusFilter.value) return false;
    if (skillFilter.value && s.skillName !== skillFilter.value) return false;
    if (searchKeyword.value) {
      const kw = searchKeyword.value.toLowerCase();
      if (!s.name.toLowerCase().includes(kw)) return false;
    }
    return true;
  });
});

function onOpen(s: Session) {
  if (['RUNNING', 'QUEUED', 'WAITING_HIL'].includes(s.status)) {
    router.push({ name: 'SessionRun', params: { sessionId: s.id } });
  } else {
    router.push({ name: 'SessionDetail', params: { sessionId: s.id } });
  }
}

async function onCancel(s: Session) {
  const ok = await ElMessageBox.confirm(`确认取消「${s.name}」？`, '取消执行', {
    type: 'warning',
  }).catch(() => false);
  if (!ok) return;
  try {
    await sessionsApi.cancel(s.id);
    ElMessage.success('已请求取消');
    await load();
  } catch (err) {
    ElMessage.error(errorMessage(err, '取消失败'));
  }
}

function onClone(s: Session) {
  router.push(`/projects/${s.projectId}/sessions/new?cloneFrom=${s.id}`);
}

async function onDelete(s: Session) {
  const ok = await ElMessageBox.confirm(`确认删除「${s.name}」？`, '删除会话', {
    type: 'warning',
  }).catch(() => false);
  if (!ok) return;
  try {
    await sessionsApi.remove(s.id);
    ElMessage.success('已删除');
    sessions.value = sessions.value.filter((x) => x.id !== s.id);
  } catch (err) {
    ElMessage.error(errorMessage(err, '删除失败'));
  }
}
</script>

<style scoped>
.panel {
  padding: 12px 0;
}

.bar {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
  align-items: center;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.state {
  padding: 16px;
}
</style>
