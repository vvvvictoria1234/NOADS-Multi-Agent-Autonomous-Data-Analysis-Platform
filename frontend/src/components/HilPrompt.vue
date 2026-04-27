<template>
  <div class="hil card">
    <div class="head">
      <span class="badge">检查点 {{ hil.checkpointNo }}</span>
      <span class="title">需要确认</span>
    </div>
    <p class="prompt">{{ hil.prompt || '请确认是否继续执行' }}</p>

    <div v-if="customMode" class="custom">
      <el-input
        v-model="customAnswer"
        type="textarea"
        :rows="3"
        maxlength="2000"
        show-word-limit
        placeholder="写下调整意见，下一步会一并提供给 agent"
      />
    </div>

    <div class="actions">
      <template v-if="!customMode">
        <el-button type="primary" :loading="loading === 'yes'" @click="onAnswer('yes')">
          继续
        </el-button>
        <el-button :loading="loading === 'custom'" @click="customMode = true">
          调整
        </el-button>
        <el-button :loading="loading === 'no'" type="danger" plain @click="onAnswer('no')">
          中止
        </el-button>
      </template>
      <template v-else>
        <el-button @click="customMode = false">取消</el-button>
        <el-button
          type="primary"
          :loading="loading === 'custom'"
          :disabled="!customAnswer.trim()"
          @click="onAnswer(customAnswer.trim())"
        >
          提交意见并继续
        </el-button>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue';
import type { HilSummary } from '@/types';

defineProps<{ hil: HilSummary }>();
const emit = defineEmits<{ (e: 'answer', value: string): void }>();

const customMode = ref(false);
const customAnswer = ref('');
const loading = ref<string | null>(null);

function onAnswer(value: string) {
  loading.value = customMode.value ? 'custom' : value;
  emit('answer', value);
}
</script>

<style scoped>
.hil {
  border: 1px solid var(--noads-amber);
  background: var(--noads-amber-bg);
}

.head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.badge {
  background: var(--noads-amber);
  color: #fff;
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 3px;
}

.title {
  font-weight: 500;
  font-size: 14px;
}

.prompt {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--noads-fg);
  line-height: 1.6;
  white-space: pre-line;
}

.custom {
  margin-bottom: 12px;
}

.actions {
  display: flex;
  gap: 8px;
}
</style>
