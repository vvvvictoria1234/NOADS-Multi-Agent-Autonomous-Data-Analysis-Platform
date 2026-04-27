<template>
  <div class="panel">
    <div class="bar">
      <div class="counts">
        {{ groupCount }} 个数据集 · 共 {{ versionCount }} 个版本
      </div>
      <el-button type="primary" :icon="Plus" @click="openUpload = true">上传数据</el-button>
    </div>

    <div v-if="loading" class="state">
      <el-skeleton :rows="3" animated />
    </div>

    <EmptyState
      v-else-if="grouped.length === 0"
      title="还没有数据集"
      hint="拖一个 CSV 上来开始分析"
      action="上传数据"
      @action="openUpload = true"
    />

    <div v-else class="list">
      <DatasetCard
        v-for="g in grouped"
        :key="g.logicalName"
        :logical-name="g.logicalName"
        :versions="g.versions"
        @preview="onPreview"
      />
    </div>

    <DatasetUploadDialog
      v-model="openUpload"
      :project-id="Number(projectId)"
      @uploaded="onUploaded"
    />
    <DatasetPreviewDialog v-model="openPreview" :dataset="previewing" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { Plus } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import { useDatasetStore } from '@/stores/dataset';
import { errorMessage } from '@/api';
import type { Dataset } from '@/types';
import DatasetCard from './DatasetCard.vue';
import DatasetUploadDialog from './DatasetUploadDialog.vue';
import DatasetPreviewDialog from './DatasetPreviewDialog.vue';
import EmptyState from './EmptyState.vue';

const props = defineProps<{ projectId: string | number }>();

const datasetStore = useDatasetStore();
const loading = ref(false);
const openUpload = ref(false);
const openPreview = ref(false);
const previewing = ref<Dataset | null>(null);

onMounted(async () => {
  loading.value = true;
  try {
    await datasetStore.fetchForProject(Number(props.projectId));
  } catch (err) {
    ElMessage.error(errorMessage(err, '数据集列表加载失败'));
  } finally {
    loading.value = false;
  }
});

const items = computed(() => datasetStore.listFor(Number(props.projectId)));

interface Group { logicalName: string; versions: Dataset[]; }

// Bucket by logical filename, then sort versions descending so v_max appears
// at the top (matches "[v2 最新]" mock in frontend-pages §6.5).
const grouped = computed<Group[]>(() => {
  const map = new Map<string, Dataset[]>();
  for (const d of items.value) {
    const list = map.get(d.logicalName) ?? [];
    list.push(d);
    map.set(d.logicalName, list);
  }
  const out: Group[] = [];
  for (const [name, vs] of map) {
    vs.sort((a, b) => b.version - a.version);
    out.push({ logicalName: name, versions: vs });
  }
  // Order groups by their newest version's upload time, newest project-wide first.
  out.sort((a, b) => {
    const at = a.versions[0]?.uploadedAt ?? '';
    const bt = b.versions[0]?.uploadedAt ?? '';
    return bt.localeCompare(at);
  });
  return out;
});

const groupCount = computed(() => grouped.value.length);
const versionCount = computed(() => items.value.length);

function onPreview(d: Dataset) {
  previewing.value = d;
  openPreview.value = true;
}

function onUploaded(_d: Dataset) {
  // Store already prepended; nothing else to do.
}
</script>

<style scoped>
.panel {
  padding: 12px 0;
}

.bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.counts {
  font-size: 12px;
  color: var(--noads-fg-soft);
}

.list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.state {
  padding: 16px;
}
</style>
