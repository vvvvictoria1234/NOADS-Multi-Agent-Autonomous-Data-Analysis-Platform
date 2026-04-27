<template>
  <div class="card featured" @click="$emit('open')">
    <div class="head">
      <span class="badge">综合报告</span>
      <span class="filename font-mono">{{ filename }}</span>
    </div>
    <p class="hint">点击预览全文 · 嵌入图表与假设结论</p>
    <div class="footer">
      <KindTag kind="REPORT" />
      <span v-if="artifact.sizeBytes != null" class="meta">{{ formatSize(artifact.sizeBytes) }}</span>
      <span class="grow" />
      <el-button type="primary" link>查看 →</el-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import KindTag from './KindTag.vue';
import type { ArtifactSummary } from '@/types';

const props = defineProps<{ artifact: ArtifactSummary }>();
defineEmits<{ (e: 'open'): void }>();

const filename = computed(() => {
  const segs = props.artifact.logicalPath.split('/');
  return segs[segs.length - 1] || props.artifact.logicalPath;
});

function formatSize(b: number) {
  if (b < 1024) return `${b} B`;
  if (b < 1024 * 1024) return `${(b / 1024).toFixed(1)} KB`;
  return `${(b / 1024 / 1024).toFixed(1)} MB`;
}
</script>

<style scoped>
.featured {
  border: 1px solid var(--noads-blue);
  background: var(--noads-blue-bg);
  margin-bottom: 16px;
  cursor: pointer;
  transition: transform 200ms ease, box-shadow 200ms ease;
}

.featured:hover {
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(55, 138, 221, 0.15);
}

.head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 6px;
}

.badge {
  background: var(--noads-blue);
  color: #fff;
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 3px;
  letter-spacing: 0.3px;
}

.filename {
  font-size: 14px;
  color: var(--noads-fg);
}

.hint {
  margin: 0 0 12px;
  font-size: 12px;
  color: var(--noads-fg-soft);
}

.footer {
  display: flex;
  align-items: center;
  gap: 10px;
}

.meta {
  font-size: 11px;
  color: var(--noads-fg-muted);
}

.grow {
  flex: 1;
}
</style>
