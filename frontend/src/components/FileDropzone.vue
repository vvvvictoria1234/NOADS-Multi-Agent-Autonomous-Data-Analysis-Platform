<template>
  <label
    class="dropzone"
    :class="{ dragging, disabled }"
    @dragover.prevent="dragging = true"
    @dragenter.prevent="dragging = true"
    @dragleave.prevent="dragging = false"
    @drop.prevent="onDrop"
  >
    <input
      ref="inputRef"
      type="file"
      class="hidden"
      :accept="accept"
      :disabled="disabled"
      @change="onSelect"
    />
    <el-icon class="icon"><UploadFilled /></el-icon>
    <div class="title">将文件拖到此处，或点击选择</div>
    <div class="hint">{{ hint }}</div>
  </label>
</template>

<script setup lang="ts">
import { ref } from 'vue';
import { UploadFilled } from '@element-plus/icons-vue';

const props = withDefaults(
  defineProps<{ accept?: string; hint?: string; disabled?: boolean }>(),
  {
    accept: '.csv,.tsv,.txt',
    hint: '支持 CSV / TSV / TXT；MVP 单文件 ≤ 100MB',
    disabled: false,
  },
);

const emit = defineEmits<{ (e: 'file', file: File): void }>();

const dragging = ref(false);
const inputRef = ref<HTMLInputElement>();

function onDrop(e: DragEvent) {
  dragging.value = false;
  if (props.disabled) return;
  const file = e.dataTransfer?.files?.[0];
  if (file) emit('file', file);
}

function onSelect(e: Event) {
  const target = e.target as HTMLInputElement;
  const file = target.files?.[0];
  if (file) emit('file', file);
  target.value = '';  // allow re-uploading the same file
}
</script>

<style scoped>
.dropzone {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  border: 1.5px dashed var(--noads-border-strong);
  border-radius: var(--noads-radius);
  padding: 32px;
  cursor: pointer;
  background: #fff;
  color: var(--noads-fg-soft);
  transition: border-color 200ms ease, background 200ms ease;
}

.dropzone.dragging {
  border-color: var(--noads-blue);
  background: var(--noads-blue-bg);
  color: var(--noads-fg);
}

.dropzone.disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.icon {
  font-size: 32px;
  color: var(--noads-fg-muted);
}

.title {
  font-size: 13px;
  color: var(--noads-fg);
  font-weight: 500;
}

.hint {
  font-size: 11px;
  color: var(--noads-fg-muted);
}

.hidden {
  display: none;
}
</style>
