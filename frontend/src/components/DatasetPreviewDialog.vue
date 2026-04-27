<template>
  <el-dialog
    :model-value="modelValue"
    :title="title"
    width="80%"
    @update:model-value="$emit('update:modelValue', $event)"
  >
    <div v-if="!dataset" class="loading">
      <el-skeleton :rows="4" animated />
    </div>
    <div v-else>
      <div class="meta-row">
        <span><b>{{ dataset.rowCount ?? '?' }}</b> 行</span>
        <span><b>{{ dataset.columnCount ?? dataset.columns?.length ?? '?' }}</b> 列</span>
        <span>{{ formatSize(dataset.sizeBytes) }}</span>
        <span class="hint">上传于 {{ formatDate(dataset.uploadedAt) }}</span>
      </div>

      <el-table
        v-if="dataset.columns?.length"
        :data="rows"
        size="small"
        border
        max-height="480"
      >
        <el-table-column
          v-for="col in dataset.columns"
          :key="col.name"
          :prop="col.name"
          :label="`${col.name} (${col.dtype})`"
          show-overflow-tooltip
          min-width="140"
        />
      </el-table>
      <el-empty v-else description="未生成 schema 预览（探测可能失败或文件类型不支持）" />
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import type { Dataset } from '@/types';

const props = defineProps<{ modelValue: boolean; dataset: Dataset | null }>();
defineEmits<{ (e: 'update:modelValue', v: boolean): void }>();

const title = computed(() =>
  props.dataset ? `${props.dataset.logicalName} · v${props.dataset.version}` : '加载中',
);

// Pivot the per-column samples into row records for el-table.
const rows = computed(() => {
  const cols = props.dataset?.columns ?? [];
  if (!cols.length) return [];
  const rowCount = Math.max(...cols.map((c) => c.sample?.length ?? 0));
  const out: Record<string, unknown>[] = [];
  for (let i = 0; i < rowCount; i++) {
    const r: Record<string, unknown> = {};
    for (const c of cols) r[c.name] = c.sample?.[i] ?? '';
    out.push(r);
  }
  return out;
});

function formatSize(b: number) {
  if (b < 1024) return `${b} B`;
  if (b < 1024 * 1024) return `${(b / 1024).toFixed(1)} KB`;
  return `${(b / 1024 / 1024).toFixed(1)} MB`;
}

function formatDate(s: string) {
  return new Date(s).toLocaleString('zh-CN');
}
</script>

<style scoped>
.loading {
  padding: 16px;
}

.meta-row {
  display: flex;
  gap: 18px;
  font-size: 12px;
  color: var(--noads-fg-soft);
  margin-bottom: 14px;
}

.meta-row .hint {
  color: var(--noads-fg-muted);
  margin-left: auto;
}
</style>
