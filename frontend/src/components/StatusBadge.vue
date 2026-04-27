<template>
  <span class="badge" :style="{ color: cfg.color, background: cfg.bg }">{{ cfg.label }}</span>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import type { SessionStatus } from '@/types';

const props = defineProps<{ status: SessionStatus }>();

const STATUS_CONFIG: Record<SessionStatus, { label: string; color: string; bg: string }> = {
  CREATED: { label: '未开始', color: '#5F5E5A', bg: '#F1EFE8' },
  QUEUED: { label: '排队中', color: '#633806', bg: '#FAEEDA' },
  RUNNING: { label: '运行中', color: '#633806', bg: '#FAEEDA' },
  WAITING_HIL: { label: '等待确认', color: '#854F0B', bg: '#FAC775' },
  COMPLETED: { label: '已完成', color: '#27500A', bg: '#EAF3DE' },
  FAILED: { label: '失败', color: '#791F1F', bg: '#FCEBEB' },
  CANCELLED: { label: '已取消', color: '#5F5E5A', bg: '#F1EFE8' },
};

const cfg = computed(() => STATUS_CONFIG[props.status] ?? STATUS_CONFIG.CREATED);
</script>

<style scoped>
.badge {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 500;
  letter-spacing: 0.2px;
  white-space: nowrap;
}
</style>
