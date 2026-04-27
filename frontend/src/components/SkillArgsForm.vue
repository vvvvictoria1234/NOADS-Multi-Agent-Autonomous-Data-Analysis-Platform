<template>
  <div class="form">
    <div v-if="!skill" class="muted">先在上一步选 Skill。</div>
    <template v-else>
      <div v-if="datasetArg" class="row">
        <label>{{ datasetArg }}</label>
        <span class="readonly font-mono">{{ datasetLabel || '(未选)' }}</span>
      </div>

      <div v-for="arg in extraArgs" :key="arg" class="row">
        <label>{{ arg }}</label>
        <el-select
          v-if="ENUMS[arg]"
          :model-value="modelValue[arg] ?? ''"
          @update:model-value="onUpdate(arg, $event)"
          style="width: 100%"
          placeholder="请选择"
        >
          <el-option v-for="opt in ENUMS[arg]" :key="opt" :label="opt" :value="opt" />
        </el-select>
        <el-input
          v-else
          :model-value="String(modelValue[arg] ?? '')"
          @update:model-value="onUpdate(arg, $event)"
          placeholder="按需填写"
        />
      </div>

      <div class="row">
        <label>会话名（可选）</label>
        <el-input
          :model-value="name"
          @update:model-value="$emit('update:name', $event)"
          maxlength="128"
          show-word-limit
          placeholder="留空将自动生成"
        />
      </div>

      <div class="preview">
        <div class="preview-label">即将执行：</div>
        <code class="font-mono">/{{ skill.name }} {{ commandPreview }}</code>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import type { SkillSummary } from '@/types';

const props = defineProps<{
  skill: SkillSummary | null;
  datasetLabel: string;
  modelValue: Record<string, unknown>;
  name: string;
}>();
const emit = defineEmits<{
  (e: 'update:modelValue', v: Record<string, unknown>): void;
  (e: 'update:name', v: string): void;
}>();

// Hard-coded enum hints for known argument names; everything else falls back
// to a free-form text input.
const ENUMS: Record<string, string[]> = {
  analysis_type: ['exploratory', 'user-behavior', 'business-metrics'],
  domain: ['user-behavior', 'e-commerce', 'finance', 'healthcare', 'general'],
  format: ['markdown', 'html'],
};

// Treat the first arg as "the dataset" — it's filled by step 1 and shown read-only.
const datasetArg = computed(() => props.skill?.argument_hint?.[0] ?? null);
const extraArgs = computed(() => (props.skill?.argument_hint ?? []).slice(1));

const commandPreview = computed(() => {
  const parts = [props.datasetLabel || '<dataset>'];
  for (const k of extraArgs.value) {
    const v = props.modelValue[k];
    parts.push(String(v ?? `<${k}>`));
  }
  return parts.join(' ');
});

function onUpdate(arg: string, val: unknown) {
  emit('update:modelValue', { ...props.modelValue, [arg]: val });
}
</script>

<style scoped>
.form {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.row {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.row label {
  font-size: 12px;
  color: var(--noads-fg-soft);
  font-weight: 500;
}

.readonly {
  background: var(--noads-bg-soft);
  border: 0.5px solid var(--noads-border);
  border-radius: 6px;
  padding: 6px 10px;
  font-size: 13px;
  color: var(--noads-fg);
}

.preview {
  margin-top: 8px;
  padding: 12px 14px;
  background: var(--noads-bg-soft);
  border-radius: var(--noads-radius-sm);
  font-size: 12px;
  color: var(--noads-fg-soft);
}

.preview-label {
  margin-bottom: 4px;
}

.preview code {
  color: var(--noads-fg);
  font-size: 13px;
}

.muted {
  color: var(--noads-fg-muted);
  font-size: 12px;
}
</style>
