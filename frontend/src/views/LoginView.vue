<template>
  <div class="login-page">
    <div class="brand-block">
      <div class="logo">NOADS</div>
      <div class="tagline">自动化数据分析平台</div>
    </div>

    <el-card class="login-card" shadow="never">
      <el-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        @submit.prevent="onSubmit"
      >
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="default" autocomplete="username" />
        </el-form-item>
        <el-form-item label="密码" prop="password">
          <el-input
            v-model="form.password"
            type="password"
            placeholder="MVP 单用户模式可留空"
            autocomplete="current-password"
            show-password
          />
        </el-form-item>
        <div class="actions">
          <el-button type="primary" :loading="loading" @click="onSubmit">登录</el-button>
          <el-button :loading="loading" @click="onDefault">默认登录</el-button>
        </div>
      </el-form>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { ElMessage, FormInstance, FormRules } from 'element-plus';
import { useAuthStore } from '@/stores/auth';
import { errorMessage } from '@/api';

const auth = useAuthStore();
const router = useRouter();
const route = useRoute();

const form = reactive({ username: 'default', password: '' });
const formRef = ref<FormInstance>();
const loading = ref(false);

const rules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
};

async function redirectAfterLogin() {
  const next = (route.query.next as string) || '/';
  await router.push(next);
}

async function onSubmit() {
  if (!formRef.value) return;
  await formRef.value.validate().then(async (valid) => {
    if (!valid) return;
    loading.value = true;
    try {
      await auth.login(form.username, form.password);
      await redirectAfterLogin();
    } catch (err) {
      ElMessage.error(errorMessage(err, '登录失败'));
    } finally {
      loading.value = false;
    }
  });
}

async function onDefault() {
  loading.value = true;
  try {
    await auth.defaultLogin();
    await redirectAfterLogin();
  } catch (err) {
    ElMessage.error(errorMessage(err, '默认登录失败 — 请检查后端是否启动'));
  } finally {
    loading.value = false;
  }
}

// MVP single-user mode: try a silent default login on first visit so the
// user lands on the Dashboard without seeing this form (frontend-pages §11.3).
onMounted(async () => {
  if (auth.isAuthenticated) {
    await redirectAfterLogin();
    return;
  }
  loading.value = true;
  try {
    await auth.defaultLogin();
    await redirectAfterLogin();
  } catch {
    // Backend is multi-user or unreachable — leave the form visible.
  } finally {
    loading.value = false;
  }
});
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  background: var(--noads-bg);
  gap: 32px;
}

.brand-block {
  text-align: center;
}

.logo {
  font-size: 32px;
  font-weight: 500;
  letter-spacing: 1px;
}

.tagline {
  font-size: 13px;
  color: var(--noads-fg-soft);
  margin-top: 4px;
}

.login-card {
  width: 360px;
  border-radius: var(--noads-radius);
  border: 0.5px solid var(--noads-border);
}

.actions {
  display: flex;
  justify-content: space-between;
  gap: 8px;
}
</style>
