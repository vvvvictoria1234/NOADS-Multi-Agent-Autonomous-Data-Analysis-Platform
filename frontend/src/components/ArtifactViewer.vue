<template>
  <el-dialog
    :model-value="modelValue"
    :title="title"
    width="80%"
    top="5vh"
    :close-on-click-modal="false"
    @update:model-value="$emit('update:modelValue', $event)"
  >
    <template #header>
      <div class="header">
        <div>
          <div class="filename font-mono">{{ artifact?.logicalPath || '...' }}</div>
          <div class="subhead">
            <KindTag v-if="artifact" :kind="artifact.kind" />
            <span v-if="artifact?.sizeBytes != null" class="meta">
              {{ formatSize(artifact.sizeBytes) }}
            </span>
          </div>
        </div>
        <div class="tools">
          <el-button :icon="Download" :disabled="!artifact" @click="download">下载</el-button>
          <el-button text :icon="Close" @click="$emit('update:modelValue', false)" />
        </div>
      </div>
    </template>

    <div v-if="!artifact" class="loading"><el-skeleton :rows="6" animated /></div>

    <!-- Markdown reports -->
    <div v-else-if="artifact.kind === 'REPORT'" class="body md-host">
      <div v-if="loading"><el-skeleton :rows="6" animated /></div>
      <MarkdownRenderer v-else :source="textContent" />
    </div>

    <!-- Charts (images) -->
    <div v-else-if="artifact.kind === 'CHART'" class="body chart-host">
      <img :src="contentUrl" :alt="artifact.logicalPath" />
    </div>

    <!-- Code: read text and pass through MarkdownRenderer with a fenced wrapper -->
    <div v-else-if="artifact.kind === 'CODE'" class="body md-host">
      <div v-if="loading"><el-skeleton :rows="6" animated /></div>
      <MarkdownRenderer v-else :source="codeFence" />
    </div>

    <!-- CSV / data preview as plain text for now (parsing CSV here is overkill) -->
    <div v-else-if="artifact.kind === 'DATA'" class="body data-host">
      <div v-if="loading"><el-skeleton :rows="6" animated /></div>
      <pre v-else class="text-pre">{{ textContent }}</pre>
    </div>

    <!-- LOG / fallback: plain text -->
    <div v-else class="body data-host">
      <div v-if="loading"><el-skeleton :rows="6" animated /></div>
      <pre v-else class="text-pre">{{ textContent }}</pre>
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue';
import { Close, Download } from '@element-plus/icons-vue';
import { ElMessage } from 'element-plus';
import { artifactsApi, errorMessage } from '@/api';
import type { ArtifactSummary } from '@/types';
import KindTag from './KindTag.vue';
import MarkdownRenderer from './MarkdownRenderer.vue';

const props = defineProps<{ modelValue: boolean; artifact: ArtifactSummary | null }>();
defineEmits<{ (e: 'update:modelValue', v: boolean): void }>();

const textContent = ref<string>('');
const loading = ref(false);

const title = computed(() => props.artifact?.logicalPath ?? '加载中');
const contentUrl = computed(() => (props.artifact ? artifactsApi.contentUrl(props.artifact.id) : ''));
const codeFence = computed(() => {
  const lang = (() => {
    const path = props.artifact?.logicalPath ?? '';
    if (path.endsWith('.py')) return 'python';
    if (path.endsWith('.js') || path.endsWith('.ts')) return 'javascript';
    if (path.endsWith('.sh')) return 'bash';
    return '';
  })();
  return '```' + lang + '\n' + (textContent.value || '') + '\n```';
});

watch(
  () => [props.modelValue, props.artifact?.id],
  async ([open, id]) => {
    if (!open || !id || !props.artifact) return;
    if (props.artifact.kind === 'CHART') return;  // images use src directly
    loading.value = true;
    textContent.value = '';
    try {
      textContent.value = await artifactsApi.textContent(props.artifact.id);
    } catch (err) {
      ElMessage.error(errorMessage(err, '产物内容加载失败'));
    } finally {
      loading.value = false;
    }
  },
  { immediate: true },
);

function formatSize(b: number) {
  if (b < 1024) return `${b} B`;
  if (b < 1024 * 1024) return `${(b / 1024).toFixed(1)} KB`;
  return `${(b / 1024 / 1024).toFixed(1)} MB`;
}

function download() {
  if (props.artifact) window.open(contentUrl.value, '_blank');
}
</script>

<style scoped>
.header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.filename {
  font-size: 14px;
  color: var(--noads-fg);
}

.subhead {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 4px;
  font-size: 11px;
  color: var(--noads-fg-muted);
}

.tools {
  display: flex;
  gap: 8px;
  align-items: center;
}

.body {
  max-height: 65vh;
  overflow: auto;
  padding: 8px 4px;
}

.chart-host {
  text-align: center;
}

.chart-host img {
  max-width: 100%;
  max-height: 65vh;
  border-radius: 6px;
}

.text-pre {
  font-family: 'JetBrains Mono', Menlo, Consolas, monospace;
  font-size: 12px;
  background: #1f1f1c;
  color: #f1eee6;
  padding: 14px 16px;
  border-radius: 8px;
  white-space: pre-wrap;
  word-break: break-all;
  margin: 0;
}

.loading {
  padding: 24px;
}
</style>
