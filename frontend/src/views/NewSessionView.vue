<template>
  <div class="page">
    <h1 class="section-title">新建分析</h1>
    <div class="section-subtitle">
      <span v-if="cloneFromSession">基于「{{ cloneFromSession.name }}」克隆 — 你可以调整参数或更换数据集。</span>
      <span v-else>三步：选数据 → 选 Skill → 填参数</span>
    </div>

    <el-steps :active="step" finish-status="success" align-center class="steps">
      <el-step title="选择数据" />
      <el-step title="选择 Skill" />
      <el-step title="填写参数" />
    </el-steps>

    <div class="step-body">
      <!-- Step 1: pick a dataset -->
      <div v-show="step === 0">
        <div v-if="datasetStore.loading" class="loading">
          <el-skeleton :rows="3" animated />
        </div>
        <EmptyState
          v-else-if="datasets.length === 0"
          title="项目下还没有数据集"
          hint="先去数据集 tab 上传一份"
          action="去上传"
          @action="$router.push(`/projects/${projectId}/datasets`)"
        />
        <el-radio-group v-else v-model="datasetId" class="dataset-list">
          <el-radio
            v-for="d in datasets"
            :key="d.id"
            :value="d.id"
            class="dataset-row"
          >
            <span class="font-mono name">{{ d.logicalName }}</span>
            <span class="ver">v{{ d.version }}</span>
            <span class="meta">
              {{ d.rowCount?.toLocaleString() ?? '?' }} 行 · {{ d.columnCount ?? '?' }} 列
            </span>
            <span class="ts">{{ formatDate(d.uploadedAt) }}</span>
          </el-radio>
        </el-radio-group>
      </div>

      <!-- Step 2: pick a skill -->
      <SkillPickerStep v-show="step === 1" v-model="skillName" />

      <!-- Step 3: fill in arguments -->
      <SkillArgsForm
        v-show="step === 2"
        :skill="selectedSkill"
        :dataset-label="datasetLabel"
        v-model="args"
        v-model:name="customName"
      />
    </div>

    <div class="footer-bar">
      <el-button @click="onBack">{{ step === 0 ? '取消' : '上一步' }}</el-button>
      <el-button
        v-if="step < 2"
        type="primary"
        :disabled="!canForward"
        @click="step++"
      >
        下一步
      </el-button>
      <el-button
        v-else
        type="primary"
        :loading="submitting"
        :disabled="!canSubmit"
        @click="onSubmit"
      >
        开始执行
      </el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import { sessionsApi, errorMessage } from '@/api';
import { useDatasetStore } from '@/stores/dataset';
import { useSkillCatalogStore } from '@/stores/skillCatalog';
import type { Session } from '@/types';
import SkillPickerStep from '@/components/SkillPickerStep.vue';
import SkillArgsForm from '@/components/SkillArgsForm.vue';
import EmptyState from '@/components/EmptyState.vue';

const props = defineProps<{ projectId: string }>();

const router = useRouter();
const route = useRoute();
const datasetStore = useDatasetStore();
const skillStore = useSkillCatalogStore();

const step = ref(0);
const datasetId = ref<number | null>(null);
const skillName = ref<string>('');
const args = ref<Record<string, unknown>>({});
const customName = ref<string>('');
const submitting = ref(false);
const cloneFromSession = ref<Session | null>(null);

const datasets = computed(() => datasetStore.listFor(Number(props.projectId)));
const selectedSkill = computed(() => skillStore.bySkillName(skillName.value));
const datasetLabel = computed(() => {
  const d = datasets.value.find((x) => x.id === datasetId.value);
  return d ? `${d.logicalName} v${d.version}` : '';
});

const canForward = computed(() => {
  if (step.value === 0) return datasetId.value != null;
  if (step.value === 1) return !!skillName.value;
  return true;
});

const canSubmit = computed(() => {
  if (datasetId.value == null || !selectedSkill.value) return false;
  // Every extra arg (beyond the first dataset slot) must have a non-empty value.
  const extra = (selectedSkill.value.argument_hint ?? []).slice(1);
  return extra.every((k) => args.value[k] != null && String(args.value[k]).trim() !== '');
});

onMounted(async () => {
  await Promise.all([
    datasetStore.fetchForProject(Number(props.projectId)).catch(() => {}),
    skillStore.ensureLoaded().catch(() => {}),
  ]);
  await maybePrefillFromClone();
});

async function maybePrefillFromClone() {
  const cloneFromId = Number(route.query.cloneFrom);
  if (!cloneFromId) return;
  try {
    const src = await sessionsApi.get(cloneFromId);
    cloneFromSession.value = src;
    datasetId.value = src.datasetId;
    skillName.value = src.skillName;
    args.value = { ...(src.args ?? {}) };
    customName.value = `${src.name} · Clone`;
    step.value = 2;
  } catch (err) {
    ElMessage.warning(errorMessage(err, '克隆来源加载失败'));
  }
}

watch(skillName, (n, prev) => {
  // Reset args when the user picks a different skill so stale fields don't
  // sneak through.
  if (n !== prev) args.value = {};
});

function onBack() {
  if (step.value === 0) {
    router.push(`/projects/${props.projectId}`);
  } else {
    step.value--;
  }
}

async function onSubmit() {
  if (!canSubmit.value || !selectedSkill.value || datasetId.value == null) return;
  submitting.value = true;
  try {
    const created = await sessionsApi.create(Number(props.projectId), {
      skillName: skillName.value,
      datasetId: datasetId.value,
      args: args.value,
      name: customName.value.trim() || undefined,
    });
    await sessionsApi.run(created.id);
    router.push({ name: 'SessionRun', params: { sessionId: created.id } });
  } catch (err) {
    ElMessage.error(errorMessage(err, '创建会话失败'));
  } finally {
    submitting.value = false;
  }
}

function formatDate(s: string) {
  return new Date(s).toLocaleString('zh-CN');
}
</script>

<style scoped>
.steps {
  margin: 24px 0;
  max-width: 720px;
}

.step-body {
  background: #fff;
  border: 0.5px solid var(--noads-border);
  border-radius: var(--noads-radius);
  padding: 24px;
  min-height: 280px;
}

.dataset-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  width: 100%;
}

.dataset-row {
  width: 100%;
  margin: 0 !important;
  padding: 10px 14px;
  border: 0.5px solid var(--noads-border);
  border-radius: var(--noads-radius-sm);
}

.dataset-row :deep(.el-radio__label) {
  display: flex;
  align-items: center;
  gap: 14px;
  width: 100%;
}

.dataset-row .name {
  font-size: 13px;
  color: var(--noads-fg);
}

.dataset-row .ver {
  color: var(--noads-fg-soft);
  font-size: 12px;
}

.dataset-row .meta {
  color: var(--noads-fg-soft);
  font-size: 12px;
}

.dataset-row .ts {
  margin-left: auto;
  font-size: 11px;
  color: var(--noads-fg-muted);
}

.loading {
  padding: 16px;
}

.footer-bar {
  display: flex;
  justify-content: space-between;
  margin-top: 24px;
}
</style>
