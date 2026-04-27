<template>
  <div class="card card-clickable project-card" @click="$emit('click')">
    <div class="title-row">
      <span class="title">{{ project.name }}</span>
      <el-dropdown trigger="click" @command="onCommand" @click.stop>
        <el-icon class="more-btn" @click.stop><MoreFilled /></el-icon>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="rename">重命名</el-dropdown-item>
            <el-dropdown-item command="delete" class="danger">删除</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
    <p v-if="project.description" class="desc">{{ project.description }}</p>
    <div class="footer">
      <span>{{ project.datasetCount ?? 0 }} 数据集</span>
      <span>·</span>
      <span>{{ project.sessionCount ?? 0 }} 会话</span>
      <span class="grow" />
      <span class="hint">{{ relTime }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { MoreFilled } from '@element-plus/icons-vue';
import type { Project } from '@/types';

const props = defineProps<{ project: Project }>();
const emit = defineEmits<{
  (e: 'click'): void;
  (e: 'rename'): void;
  (e: 'delete'): void;
}>();

function onCommand(cmd: string) {
  if (cmd === 'rename') emit('rename');
  if (cmd === 'delete') emit('delete');
}

const relTime = computed(() => {
  const ts = props.project.updatedAt;
  if (!ts) return '';
  const diff = Date.now() - new Date(ts).getTime();
  const m = Math.floor(diff / 60_000);
  if (m < 1) return '刚刚';
  if (m < 60) return `${m} 分钟前`;
  const h = Math.floor(m / 60);
  if (h < 24) return `${h} 小时前`;
  const d = Math.floor(h / 24);
  return `${d} 天前`;
});
</script>

<style scoped>
.project-card {
  display: flex;
  flex-direction: column;
  min-height: 110px;
}

.title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.title {
  font-size: 14px;
  font-weight: 500;
  color: var(--noads-fg);
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.more-btn {
  color: var(--noads-fg-muted);
  font-size: 16px;
  cursor: pointer;
}

.more-btn:hover {
  color: var(--noads-fg);
}

.desc {
  margin: 8px 0 0;
  font-size: 12px;
  color: var(--noads-fg-soft);
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.footer {
  margin-top: auto;
  padding-top: 12px;
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 11px;
  color: var(--noads-fg-muted);
}

.grow {
  flex: 1;
}

.hint {
  color: var(--noads-fg-muted);
}

.danger {
  color: var(--noads-red);
}
</style>
