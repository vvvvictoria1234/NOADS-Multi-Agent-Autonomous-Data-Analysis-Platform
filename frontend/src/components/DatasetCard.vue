<template>
  <div class="card dataset-card">
    <div class="title-row">
      <span class="name font-mono">{{ logicalName }}</span>
      <span class="latest-badge">v{{ versions[0]?.version }} 最新</span>
    </div>
    <div class="meta-line">
      <span v-if="versions[0]?.rowCount != null">{{ versions[0].rowCount.toLocaleString() }} 行</span>
      <span v-if="versions[0]?.columnCount != null">{{ versions[0].columnCount }} 列</span>
      <span>{{ formatSize(versions[0]?.sizeBytes) }}</span>
    </div>

    <div class="versions">
      <div v-for="v in versions" :key="v.id" class="version-row">
        <span class="ver">v{{ v.version }}</span>
        <span class="ts">{{ formatDate(v.uploadedAt) }}</span>
        <span class="grow" />
        <el-button link size="small" @click="$emit('preview', v)">预览</el-button>
        <el-button link size="small" @click="onDownload(v.id)">下载</el-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { datasetsApi } from '@/api';
import type { Dataset } from '@/types';

defineProps<{ logicalName: string; versions: Dataset[] }>();
defineEmits<{ (e: 'preview', dataset: Dataset): void }>();

function formatSize(b?: number) {
  if (b == null) return '';
  if (b < 1024) return `${b} B`;
  if (b < 1024 * 1024) return `${(b / 1024).toFixed(1)} KB`;
  return `${(b / 1024 / 1024).toFixed(1)} MB`;
}

function formatDate(s?: string) {
  return s ? new Date(s).toLocaleString('zh-CN') : '';
}

function onDownload(did: number) {
  window.open(datasetsApi.contentUrl(did), '_blank');
}
</script>

<style scoped>
.dataset-card {
  display: flex;
  flex-direction: column;
}

.title-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 4px;
}

.name {
  font-size: 14px;
  font-weight: 500;
  color: var(--noads-fg);
}

.latest-badge {
  font-size: 11px;
  background: var(--noads-cyan);
  color: #fff;
  padding: 1px 7px;
  border-radius: 3px;
}

.meta-line {
  display: flex;
  gap: 14px;
  font-size: 12px;
  color: var(--noads-fg-soft);
  margin-bottom: 12px;
}

.versions {
  border-top: 0.5px solid var(--noads-border);
  padding-top: 8px;
  display: flex;
  flex-direction: column;
}

.version-row {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 4px 0;
  font-size: 12px;
  color: var(--noads-fg-soft);
}

.ver {
  font-family: 'JetBrains Mono', Menlo, Consolas, monospace;
  color: var(--noads-fg);
  min-width: 32px;
}

.ts {
  color: var(--noads-fg-muted);
}

.grow {
  flex: 1;
}
</style>
