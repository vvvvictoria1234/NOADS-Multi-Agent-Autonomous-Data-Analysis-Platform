<template>
  <el-dialog
    :model-value="modelValue"
    title="上传数据集"
    width="520"
    :close-on-click-modal="!uploading"
    @update:model-value="onClose"
  >
    <div v-if="!file" class="dropzone-wrap">
      <FileDropzone @file="onPick" />
    </div>

    <div v-else class="picked">
      <div class="row">
        <span class="name font-mono">{{ file.name }}</span>
        <span class="size">{{ formatSize(file.size) }}</span>
      </div>
      <el-progress
        v-if="uploading || pct === 100"
        :percentage="pct"
        :status="pct === 100 ? 'success' : ''"
      />
      <el-button v-if="!uploading" link @click="file = null">重新选择</el-button>
    </div>

    <template #footer>
      <el-button :disabled="uploading" @click="onClose(false)">取消</el-button>
      <el-button type="primary" :loading="uploading" :disabled="!file" @click="onUpload">
        上传
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import { useDatasetStore } from '@/stores/dataset';
import { errorMessage } from '@/api';
import type { Dataset } from '@/types';
import FileDropzone from './FileDropzone.vue';

const props = defineProps<{ modelValue: boolean; projectId: number }>();
const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void;
  (e: 'uploaded', dataset: Dataset): void;
}>();

const datasetStore = useDatasetStore();
const file = ref<File | null>(null);
const pct = ref(0);
const uploading = ref(false);

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      file.value = null;
      pct.value = 0;
      uploading.value = false;
    }
  },
);

function onPick(f: File) {
  file.value = f;
  pct.value = 0;
}

async function onUpload() {
  if (!file.value) return;
  uploading.value = true;
  try {
    const created = await datasetStore.upload(props.projectId, file.value, (p) => (pct.value = p));
    ElMessage.success(`已上传 ${created.logicalName} v${created.version}`);
    emit('uploaded', created);
    onClose(false);
  } catch (err) {
    ElMessage.error(errorMessage(err, '上传失败'));
  } finally {
    uploading.value = false;
  }
}

function onClose(open: boolean) {
  if (uploading.value && !open) return;
  emit('update:modelValue', open);
}

function formatSize(bytes: number) {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  if (bytes < 1024 * 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
  return `${(bytes / 1024 / 1024 / 1024).toFixed(2)} GB`;
}
</script>

<style scoped>
.dropzone-wrap {
  margin: 8px 0;
}

.picked {
  margin: 12px 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.row {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.name {
  font-size: 13px;
  color: var(--noads-fg);
}

.size {
  font-size: 11px;
  color: var(--noads-fg-muted);
}
</style>
