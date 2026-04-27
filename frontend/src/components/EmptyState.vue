<template>
  <div class="empty">
    <el-icon class="icon"><FolderOpened /></el-icon>
    <div class="title">{{ title }}</div>
    <div v-if="hint" class="hint">{{ hint }}</div>
    <el-button v-if="action" type="primary" :icon="Plus" class="action" @click="$emit('action')">
      {{ action }}
    </el-button>
  </div>
</template>

<script setup lang="ts">
import { FolderOpened, Plus } from '@element-plus/icons-vue';

defineProps<{ title: string; hint?: string; action?: string }>();
defineEmits<{ (e: 'action'): void }>();
</script>

<style scoped>
.empty {
  text-align: center;
  padding: 80px 24px;
  color: var(--noads-fg-soft);
}

.icon {
  font-size: 40px;
  color: var(--noads-fg-muted);
}

.title {
  font-size: 16px;
  font-weight: 500;
  color: var(--noads-fg);
  margin-top: 12px;
}

.hint {
  font-size: 13px;
  margin-top: 6px;
}

.action {
  margin-top: 16px;
}
</style>
