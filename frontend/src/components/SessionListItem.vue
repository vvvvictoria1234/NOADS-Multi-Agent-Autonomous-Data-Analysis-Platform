<template>
  <div class="card session-row" @click="$emit('open')">
    <div class="left">
      <div class="head">
        <StatusBadge :status="session.status" />
        <span class="name">{{ session.name }}</span>
      </div>
      <div class="meta-line">
        <SkillTag :skill="session.skillName" />
        <span class="meta">dataset id={{ session.datasetId }}</span>
        <span class="meta">{{ relTime }}</span>
        <span v-if="duration" class="meta">耗时 {{ duration }}</span>
      </div>
      <div v-if="session.errorMessage" class="error">{{ session.errorMessage }}</div>
    </div>
    <div class="actions" @click.stop>
      <template v-if="isActive">
        <el-button size="small" type="danger" plain @click="$emit('cancel')">取消</el-button>
        <el-button size="small" type="primary" @click="$emit('open')">查看进度 →</el-button>
      </template>
      <template v-else>
        <el-button size="small" :icon="Refresh" @click="$emit('clone')">
          {{ session.status === 'FAILED' ? '重试' : '克隆重跑' }}
        </el-button>
        <el-button size="small" type="primary" @click="$emit('open')">查看详情 →</el-button>
        <el-dropdown trigger="click" @command="onMore">
          <el-button size="small" link><el-icon><MoreFilled /></el-icon></el-button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="delete" class="danger">删除</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { MoreFilled, Refresh } from '@element-plus/icons-vue';
import StatusBadge from './StatusBadge.vue';
import SkillTag from './SkillTag.vue';
import type { Session } from '@/types';

const props = defineProps<{ session: Session }>();
const emit = defineEmits<{
  (e: 'open'): void;
  (e: 'cancel'): void;
  (e: 'clone'): void;
  (e: 'delete'): void;
}>();

const isActive = computed(() => ['RUNNING', 'QUEUED', 'WAITING_HIL'].includes(props.session.status));

const relTime = computed(() => {
  const ts = props.session.startedAt ?? props.session.createdAt;
  const ms = Date.now() - new Date(ts).getTime();
  const m = Math.floor(ms / 60_000);
  if (m < 1) return '刚刚';
  if (m < 60) return `${m} 分钟前`;
  const h = Math.floor(m / 60);
  if (h < 24) return `${h} 小时前`;
  const d = Math.floor(h / 24);
  return `${d} 天前`;
});

const duration = computed(() => {
  const s = props.session;
  if (!s.startedAt || !s.completedAt) return '';
  const ms = new Date(s.completedAt).getTime() - new Date(s.startedAt).getTime();
  const sec = Math.floor(ms / 1000);
  if (sec < 60) return `${sec} 秒`;
  const m = Math.floor(sec / 60);
  return `${m} 分 ${sec % 60} 秒`;
});

function onMore(cmd: string) {
  if (cmd === 'delete') emit('delete');
}
</script>

<style scoped>
.session-row {
  display: flex;
  align-items: center;
  gap: 16px;
  cursor: pointer;
}

.left {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 6px;
  overflow: hidden;
}

.head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.name {
  font-size: 14px;
  font-weight: 500;
  color: var(--noads-fg);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.meta-line {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 11px;
  color: var(--noads-fg-muted);
  align-items: center;
}

.error {
  font-size: 11px;
  color: var(--noads-red);
}

.actions {
  display: flex;
  gap: 6px;
  align-items: center;
}

.danger {
  color: var(--noads-red);
}
</style>
