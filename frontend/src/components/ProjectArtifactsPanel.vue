<template>
  <div class="panel">
    <div class="filter-row">
      <el-radio-group v-model="kindFilter" size="small">
        <el-radio-button value="ALL">全部 ({{ artifacts.length }})</el-radio-button>
        <el-radio-button
          v-for="k in KIND_ORDER"
          :key="k"
          :value="k"
          :disabled="kindCount(k) === 0"
        >
          <KindTag :kind="k" /> ({{ kindCount(k) }})
        </el-radio-button>
      </el-radio-group>
    </div>

    <div v-if="loading" class="state"><el-skeleton :rows="3" animated /></div>

    <EmptyState
      v-else-if="artifacts.length === 0"
      title="项目还没有产物"
      hint="跑一次会话后，产物会按 Session 在这里聚合展示"
    />

    <div v-else class="groups">
      <div v-for="g in groups" :key="g.sessionId" class="group">
        <div class="group-head">
          <span class="bar" />
          <div class="group-meta">
            <router-link :to="`/sessions/${g.sessionId}`" class="session-link">
              会话 #{{ g.sessionId }}
            </router-link>
            <span class="hint">{{ g.items.length }} 件 · 最近更新 {{ relTime(g.latest) }}</span>
          </div>
        </div>
        <div class="art-grid">
          <ArtifactCard
            v-for="a in g.items"
            :key="a.id"
            :artifact="a"
            @click="openArtifact(a)"
          />
        </div>
      </div>
    </div>

    <ArtifactViewer v-model="viewerOpen" :artifact="viewing" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { artifactsApi, errorMessage } from '@/api';
import type { ArtifactKind, ArtifactSummary } from '@/types';
import ArtifactCard from './ArtifactCard.vue';
import ArtifactViewer from './ArtifactViewer.vue';
import KindTag from './KindTag.vue';
import EmptyState from './EmptyState.vue';

const props = defineProps<{ projectId: string | number }>();

const KIND_ORDER: ArtifactKind[] = ['REPORT', 'CHART', 'CODE', 'DATA', 'LOG'];

const artifacts = ref<ArtifactSummary[]>([]);
const loading = ref(false);
const kindFilter = ref<'ALL' | ArtifactKind>('ALL');
const viewerOpen = ref(false);
const viewing = ref<ArtifactSummary | null>(null);

onMounted(async () => {
  loading.value = true;
  try {
    artifacts.value = await artifactsApi.listForProject(Number(props.projectId));
  } catch (err) {
    ElMessage.error(errorMessage(err, '产物列表加载失败'));
  } finally {
    loading.value = false;
  }
});

interface Group {
  sessionId: number;
  items: ArtifactSummary[];
  latest: string;
}

const filteredArtifacts = computed(() => {
  if (kindFilter.value === 'ALL') return artifacts.value;
  return artifacts.value.filter((a) => a.kind === kindFilter.value);
});

// Group by sessionId; preserve global newest-first ordering by sorting groups
// by their newest artifact's createdAt.
const groups = computed<Group[]>(() => {
  const map = new Map<number, ArtifactSummary[]>();
  for (const a of filteredArtifacts.value) {
    const list = map.get(a.sessionId) ?? [];
    list.push(a);
    map.set(a.sessionId, list);
  }
  const out: Group[] = [];
  for (const [sid, items] of map) {
    items.sort((a, b) => b.createdAt.localeCompare(a.createdAt));
    out.push({ sessionId: sid, items, latest: items[0]?.createdAt ?? '' });
  }
  out.sort((a, b) => b.latest.localeCompare(a.latest));
  return out;
});

function kindCount(k: ArtifactKind) {
  return artifacts.value.filter((a) => a.kind === k).length;
}

function openArtifact(a: ArtifactSummary) {
  viewing.value = a;
  viewerOpen.value = true;
}

function relTime(ts: string) {
  if (!ts) return '';
  const ms = Date.now() - new Date(ts).getTime();
  const m = Math.floor(ms / 60_000);
  if (m < 1) return '刚刚';
  if (m < 60) return `${m} 分钟前`;
  const h = Math.floor(m / 60);
  if (h < 24) return `${h} 小时前`;
  const d = Math.floor(h / 24);
  return `${d} 天前`;
}
</script>

<style scoped>
.panel {
  padding: 12px 0;
}

.filter-row {
  margin-bottom: 16px;
}

.groups {
  display: flex;
  flex-direction: column;
  gap: 24px;
}

.group {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.group-head {
  display: flex;
  align-items: center;
  gap: 12px;
}

.bar {
  width: 4px;
  height: 22px;
  background: var(--noads-coral);
  border-radius: 2px;
}

.group-meta {
  display: flex;
  align-items: baseline;
  gap: 14px;
}

.session-link {
  font-size: 13px;
  color: var(--noads-fg);
  font-weight: 500;
}

.hint {
  font-size: 11px;
  color: var(--noads-fg-muted);
}

.art-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 10px;
}

.state {
  padding: 16px;
}
</style>
