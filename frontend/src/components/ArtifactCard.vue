<template>
  <div class="card card-clickable artifact-card" @click="$emit('click')">
    <div class="head">
      <KindTag :kind="artifact.kind" />
      <span class="name font-mono">{{ filename }}</span>
    </div>
    <div class="meta">
      <span v-if="artifact.sizeBytes != null">{{ formatSize(artifact.sizeBytes) }}</span>
      <span class="grow" />
      <span class="ts">{{ formatTime(artifact.createdAt) }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import KindTag from './KindTag.vue';
import type { ArtifactSummary } from '@/types';

const props = defineProps<{ artifact: ArtifactSummary }>();
defineEmits<{ (e: 'click'): void }>();

const filename = computed(() => {
  const segs = props.artifact.logicalPath.split('/');
  return segs[segs.length - 1] || props.artifact.logicalPath;
});

function formatSize(b: number) {
  if (b < 1024) return `${b} B`;
  if (b < 1024 * 1024) return `${(b / 1024).toFixed(1)} KB`;
  return `${(b / 1024 / 1024).toFixed(1)} MB`;
}

function formatTime(s: string) {
  const ms = Date.now() - new Date(s).getTime();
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
.artifact-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px 14px;
}

.head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.name {
  font-size: 13px;
  color: var(--noads-fg);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.meta {
  display: flex;
  font-size: 11px;
  color: var(--noads-fg-muted);
  align-items: center;
  gap: 8px;
}

.grow {
  flex: 1;
}
</style>
