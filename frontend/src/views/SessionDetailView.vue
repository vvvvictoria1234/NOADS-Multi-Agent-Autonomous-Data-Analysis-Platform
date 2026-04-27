<template>
  <div class="page">
    <div v-if="!session" class="loading"><el-skeleton :rows="6" animated /></div>
    <template v-else>
      <div class="header">
        <div>
          <div class="title-row">
            <h1 class="section-title">{{ session.name }}</h1>
            <StatusBadge :status="session.status" />
          </div>
          <div class="section-subtitle">
            <span v-if="session.completedAt">
              {{ formatDate(session.completedAt) }} · 耗时 {{ duration }}
            </span>
            <span v-else-if="session.startedAt">
              开始于 {{ formatDate(session.startedAt) }}
            </span>
            <span v-else>{{ formatDate(session.createdAt) }} · 未开始</span>
          </div>
        </div>
        <div class="actions">
          <el-button :icon="Edit" @click="onRename">重命名</el-button>
          <el-button :icon="Download" @click="downloadBundle">下载 ZIP</el-button>
          <el-button type="primary" :icon="Refresh" @click="onClone">克隆重跑</el-button>
        </div>
      </div>

      <div v-if="session.errorMessage" class="banner banner-err">
        <strong>失败：</strong> {{ session.errorMessage }}
      </div>

      <div class="meta-card card">
        <div class="meta-cell"><label>Skill</label><span><SkillTag :skill="session.skillName" /></span></div>
        <div class="meta-cell"><label>Dataset</label><span class="font-mono">id={{ session.datasetId }}</span></div>
        <div class="meta-cell"><label>参数</label>
          <span v-if="argsLine" class="font-mono">{{ argsLine }}</span>
          <span v-else class="muted">(无)</span>
        </div>
        <div class="meta-cell"><label>血缘</label>
          <router-link
            v-if="session.parentSessionId"
            :to="`/sessions/${session.parentSessionId}`"
            class="lineage"
          >
            ← 父会话 {{ session.parentSessionId }}
          </router-link>
          <span v-else class="muted">(独立)</span>
        </div>
      </div>

      <FeaturedReport
        v-if="featuredArtifact"
        :artifact="featuredArtifact"
        @open="openArtifact(featuredArtifact!)"
      />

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

      <EmptyState
        v-if="artifacts.length === 0"
        title="还没有产物"
        hint="如果会话已完成但没有产物，可能是被取消或写入失败"
      />

      <div v-else class="art-grid">
        <ArtifactCard
          v-for="a in filteredArtifacts"
          :key="a.id"
          :artifact="a"
          @click="openArtifact(a)"
        />
      </div>

      <ArtifactViewer v-model="viewerOpen" :artifact="viewing" />
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { Download, Edit, Refresh } from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { sessionsApi, errorMessage } from '@/api';
import type { ArtifactKind, ArtifactSummary, Session } from '@/types';
import StatusBadge from '@/components/StatusBadge.vue';
import SkillTag from '@/components/SkillTag.vue';
import KindTag from '@/components/KindTag.vue';
import ArtifactCard from '@/components/ArtifactCard.vue';
import ArtifactViewer from '@/components/ArtifactViewer.vue';
import EmptyState from '@/components/EmptyState.vue';
import FeaturedReport from '@/components/FeaturedReport.vue';

const props = defineProps<{ sessionId: string }>();
const router = useRouter();

const session = ref<Session | null>(null);
const artifacts = ref<ArtifactSummary[]>([]);
const kindFilter = ref<'ALL' | ArtifactKind>('ALL');
const viewerOpen = ref(false);
const viewing = ref<ArtifactSummary | null>(null);

const KIND_ORDER: ArtifactKind[] = ['REPORT', 'CHART', 'CODE', 'DATA', 'LOG'];

const FEATURED_PATTERNS = [
  /comprehensive_analysis_report\.md$/i,
  /final_report\.md$/i,
  /summary\.md$/i,
];

onMounted(async () => {
  try {
    const sess = await sessionsApi.get(Number(props.sessionId));
    if (['RUNNING', 'QUEUED', 'WAITING_HIL'].includes(sess.status)) {
      router.replace({ name: 'SessionRun', params: { sessionId: props.sessionId } });
      return;
    }
    session.value = sess;
    artifacts.value = sess.artifacts ?? [];
  } catch (err) {
    ElMessage.error(errorMessage(err, '会话详情加载失败'));
  }
});

const filteredArtifacts = computed(() => {
  if (kindFilter.value === 'ALL') return artifacts.value;
  return artifacts.value.filter((a) => a.kind === kindFilter.value);
});

function kindCount(k: ArtifactKind) {
  return artifacts.value.filter((a) => a.kind === k).length;
}

const argsLine = computed(() => {
  if (!session.value?.args) return '';
  const entries = Object.entries(session.value.args);
  if (entries.length === 0) return '';
  return entries.map(([k, v]) => `${k}=${v}`).join(', ');
});

const duration = computed(() => {
  const s = session.value;
  if (!s?.startedAt || !s?.completedAt) return '';
  const ms = new Date(s.completedAt).getTime() - new Date(s.startedAt).getTime();
  const sec = Math.floor(ms / 1000);
  if (sec < 60) return `${sec} 秒`;
  const m = Math.floor(sec / 60);
  return `${m} 分 ${sec % 60} 秒`;
});

const featuredArtifact = computed(
  () => artifacts.value.find((a) => a.kind === 'REPORT' && FEATURED_PATTERNS.some((p) => p.test(a.logicalPath))) ?? null,
);

function openArtifact(a: ArtifactSummary) {
  viewing.value = a;
  viewerOpen.value = true;
}

function downloadBundle() {
  if (!session.value) return;
  window.open(sessionsApi.bundleUrl(session.value.id), '_blank');
}

async function onRename() {
  if (!session.value) return;
  const result = await ElMessageBox.prompt('新的会话名称', '重命名', {
    inputValue: session.value.name,
    inputValidator: (v) => (v && v.trim() ? true : '名称不能为空'),
  }).catch(() => null);
  if (!result) return;
  try {
    const updated = await sessionsApi.update(session.value.id, {
      name: (result.value as string).trim(),
    });
    session.value = { ...session.value, ...updated };
    ElMessage.success('已更新');
  } catch (err) {
    ElMessage.error(errorMessage(err, '重命名失败'));
  }
}

function onClone() {
  if (!session.value) return;
  router.push(
    `/projects/${session.value.projectId}/sessions/new?cloneFrom=${session.value.id}`,
  );
}

function formatDate(s: string) {
  return new Date(s).toLocaleString('zh-CN');
}
</script>

<style scoped>
.header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 16px;
  gap: 16px;
}

.title-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.actions {
  display: flex;
  gap: 8px;
  align-items: flex-start;
}

.banner {
  padding: 10px 14px;
  border-radius: var(--noads-radius-sm);
  margin-bottom: 14px;
  font-size: 13px;
}

.banner-err {
  background: var(--noads-red-bg);
  color: var(--noads-red);
}

.meta-card {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 16px;
  margin-bottom: 16px;
}

.meta-cell {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.meta-cell label {
  font-size: 11px;
  color: var(--noads-fg-muted);
}

.meta-cell span {
  font-size: 13px;
  color: var(--noads-fg);
}

.muted {
  color: var(--noads-fg-muted);
  font-size: 12px;
}

.lineage {
  font-size: 12px;
}

.filter-row {
  margin: 16px 0;
}

.art-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 12px;
}

.loading {
  padding: 32px;
}
</style>
