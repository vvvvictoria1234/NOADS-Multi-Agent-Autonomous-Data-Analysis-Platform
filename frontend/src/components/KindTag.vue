<template>
  <span class="kind-tag" :style="{ color: cfg.color, background: cfg.bg }">{{ cfg.label }}</span>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import type { ArtifactKind } from '@/types';

const props = defineProps<{ kind: ArtifactKind }>();

const KIND_CONFIG: Record<ArtifactKind, { label: string; color: string; bg: string }> = {
  REPORT: { label: '报告', color: '#0C447C', bg: '#E6F1FB' },
  CHART: { label: '图表', color: '#72243E', bg: '#FBEAF0' },
  CODE: { label: '代码', color: '#633806', bg: '#FAEEDA' },
  DATA: { label: '数据', color: '#3C3489', bg: '#EEEDFE' },
  LOG: { label: '日志', color: '#5F5E5A', bg: '#F1EFE8' },
};

const cfg = computed(() => KIND_CONFIG[props.kind] ?? KIND_CONFIG.LOG);
</script>

<style scoped>
.kind-tag {
  display: inline-flex;
  padding: 1px 7px;
  border-radius: 3px;
  font-size: 10px;
  font-weight: 500;
  letter-spacing: 0.3px;
}
</style>
