<template>
  <el-dialog
    :model-value="modelValue"
    title="新建项目"
    width="480"
    :close-on-click-modal="false"
    @update:model-value="$emit('update:modelValue', $event)"
  >
    <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
      <el-form-item label="项目名称" prop="name">
        <el-input v-model="form.name" maxlength="128" show-word-limit placeholder="例如：Q3 用户留存分析" />
      </el-form-item>
      <el-form-item label="描述（可选）" prop="description">
        <el-input
          v-model="form.description"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-word-limit
          placeholder="一段话说清这个项目要回答什么问题"
        />
      </el-form-item>
      <el-form-item label="领域提示（可选）" prop="domainHint">
        <el-input v-model="form.domainHint" maxlength="64" placeholder="例如：user-behavior、e-commerce" />
        <div class="hint">用于给 skill 注入领域上下文，可留空。</div>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="$emit('update:modelValue', false)">取消</el-button>
      <el-button type="primary" :loading="loading" @click="onSubmit">创建</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { reactive, ref, watch } from 'vue';
import { ElMessage, FormInstance, FormRules } from 'element-plus';
import { useProjectStore } from '@/stores/project';
import { errorMessage } from '@/api';
import type { Project } from '@/types';

const props = defineProps<{ modelValue: boolean }>();
const emit = defineEmits<{
  (e: 'update:modelValue', v: boolean): void;
  (e: 'created', project: Project): void;
}>();

const store = useProjectStore();
const formRef = ref<FormInstance>();
const loading = ref(false);

const form = reactive({ name: '', description: '', domainHint: '' });
const rules: FormRules = {
  name: [{ required: true, message: '请输入名称', trigger: 'blur' }],
};

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      form.name = '';
      form.description = '';
      form.domainHint = '';
    }
  },
);

async function onSubmit() {
  if (!formRef.value) return;
  await formRef.value.validate(async (valid) => {
    if (!valid) return;
    loading.value = true;
    try {
      const created = await store.create({
        name: form.name.trim(),
        description: form.description.trim() || undefined,
        domainHint: form.domainHint.trim() || undefined,
      });
      ElMessage.success('项目已创建');
      emit('created', created);
      emit('update:modelValue', false);
    } catch (err) {
      ElMessage.error(errorMessage(err, '创建失败'));
    } finally {
      loading.value = false;
    }
  });
}
</script>

<style scoped>
.hint {
  font-size: 11px;
  color: var(--noads-fg-muted);
  margin-top: 4px;
}
</style>
