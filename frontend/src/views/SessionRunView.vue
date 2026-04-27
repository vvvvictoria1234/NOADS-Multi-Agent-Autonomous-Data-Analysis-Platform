<template>
  <div class="page">
    <div v-if="!run.session" class="loading"><el-skeleton :rows="4" animated /></div>
    <template v-else>
      <div class="header">
        <div>
          <h1 class="section-title">{{ run.session.name }}</h1>
          <div class="section-subtitle">
            <SkillTag :skill="run.session.skillName" />
            <span class="meta">运行 {{ runDuration }}</span>
          </div>
        </div>
        <div class="actions">
          <StatusBadge :status="run.status" />
          <el-button
            v-if="!run.isTerminal"
            type="danger"
            plain
            :loading="cancelling"
            @click="onCancel"
          >
            取消
          </el-button>
        </div>
      </div>

      <div v-if="sseError" class="banner banner-warn">
        {{ sseError }} <el-button link @click="reload">刷新页面</el-button>
      </div>

      <div v-if="run.error" class="banner banner-err">
        <strong>失败：</strong> {{ run.error }}
      </div>

      <div class="progress card">
        <div class="progress-row">
          <span>进度</span>
          <span class="grow" />
          <span class="step-counter">{{ completedCount }} / {{ run.stepList.length || '?' }} 步</span>
        </div>
        <el-progress :percentage="progressPct" :stroke-width="6" :show-text="false" />
      </div>

      <HilPrompt
        v-if="run.pendingHil"
        :hil="run.pendingHil"
        @answer="onAnswerHil"
      />

      <div class="log-section">
        <div class="log-title">执行日志</div>
        <StepCard
          v-for="step in run.stepList"
          :key="step.number"
          :step="step"
          :default-open="step.status !== 'completed'"
        />
        <div v-if="run.stepList.length === 0" class="muted">等待第一个 step…</div>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage, ElMessageBox } from 'element-plus';
import { sessionsApi, errorMessage } from '@/api';
import { useSessionRunStore } from '@/stores/sessionRun';
import { useSseStream } from '@/composables/useSseStream';
import StatusBadge from '@/components/StatusBadge.vue';
import SkillTag from '@/components/SkillTag.vue';
import StepCard from '@/components/StepCard.vue';
import HilPrompt from '@/components/HilPrompt.vue';

const props = defineProps<{ sessionId: string }>();
const router = useRouter();
const run = useSessionRunStore();

const cancelling = ref(false);
const answering = ref(false);
const sseError = ref<string | null>(null);
const startedAt = ref<number>(Date.now());
const tick = ref(Date.now());
let tickTimer: ReturnType<typeof setInterval> | null = null;
let disconnect: (() => void) | null = null;

onMounted(async () => {
  run.reset();
  try {
    const sess = await sessionsApi.get(Number(props.sessionId));
    run.bind(sess);
    if (sess.startedAt) startedAt.value = new Date(sess.startedAt).getTime();
    if (run.isTerminal) {
      // Already done — bounce to the detail view per frontend-pages §8.2.
      router.replace({ name: 'SessionDetail', params: { sessionId: props.sessionId } });
      return;
    }
    if (sess.artifacts?.length) run.adoptArtifacts(sess.artifacts);
    subscribe();
    tickTimer = setInterval(() => (tick.value = Date.now()), 1_000);
  } catch (err) {
    ElMessage.error(errorMessage(err, '会话加载失败'));
  }
});

onBeforeUnmount(() => {
  disconnect?.();
  if (tickTimer) clearInterval(tickTimer);
});

watch(
  () => run.isTerminal,
  (terminal) => {
    if (!terminal) return;
    if (run.status === 'COMPLETED') {
      ElMessage.success('执行完成');
    }
    setTimeout(() => {
      router.push({ name: 'SessionDetail', params: { sessionId: props.sessionId } });
    }, 1_500);
  },
);

function subscribe() {
  const { error, disconnect: stop } = useSseStream(sessionsApi.eventsUrl(Number(props.sessionId)), {
    onEvent: (e) => run.handleEvent(e),
  });
  watch(error, (msg) => (sseError.value = msg));
  disconnect = stop;
}

const completedCount = computed(
  () => run.stepList.filter((s) => s.status === 'completed').length,
);

const progressPct = computed(() => {
  const total = run.stepList.length;
  if (!total) return 0;
  return Math.round((completedCount.value / total) * 100);
});

const runDuration = computed(() => {
  const ms = tick.value - startedAt.value;
  if (ms < 1000) return '刚开始';
  const s = Math.floor(ms / 1000);
  if (s < 60) return `${s} 秒`;
  const m = Math.floor(s / 60);
  return `${m}分${s % 60}秒`;
});

async function onCancel() {
  const ok = await ElMessageBox.confirm(
    '确认取消这次执行？已产生的产物会保留，但后续步骤不会继续。',
    '取消执行',
    { type: 'warning', confirmButtonText: '取消执行', cancelButtonText: '继续运行' },
  ).catch(() => false);
  if (!ok) return;
  cancelling.value = true;
  try {
    await sessionsApi.cancel(Number(props.sessionId));
  } catch (err) {
    ElMessage.error(errorMessage(err, '取消失败'));
  } finally {
    cancelling.value = false;
  }
}

async function onAnswerHil(answer: string) {
  if (!run.pendingHil) return;
  answering.value = true;
  try {
    // The Python event stream may have flagged HIL before we refreshed the
    // session; if the placeholder id is still -1, fetch the persisted HIL row.
    let hilId = run.pendingHil.id;
    if (hilId < 0) {
      const sess = await sessionsApi.get(Number(props.sessionId));
      const fresh = (sess.hilRequests ?? []).find(
        (h) => h.status === 'PENDING' && h.checkpointNo === run.pendingHil!.checkpointNo,
      );
      if (!fresh) {
        ElMessage.warning('正在等待后端落库，请稍候再试');
        return;
      }
      hilId = fresh.id;
    }
    await sessionsApi.answerHil(Number(props.sessionId), hilId, answer);
  } catch (err) {
    ElMessage.error(errorMessage(err, '提交回答失败'));
  } finally {
    answering.value = false;
  }
}

function reload() {
  window.location.reload();
}
</script>

<style scoped>
.header {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
  margin-bottom: 16px;
}

.actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.meta {
  margin-left: 12px;
  color: var(--noads-fg-muted);
}

.banner {
  padding: 10px 14px;
  border-radius: var(--noads-radius-sm);
  margin-bottom: 14px;
  font-size: 13px;
}

.banner-warn {
  background: var(--noads-amber-bg);
  color: var(--noads-fg);
}

.banner-err {
  background: var(--noads-red-bg);
  color: var(--noads-red);
}

.progress {
  margin-bottom: 16px;
  background: #fff;
}

.progress-row {
  display: flex;
  align-items: center;
  font-size: 12px;
  color: var(--noads-fg-soft);
  margin-bottom: 6px;
}

.grow {
  flex: 1;
}

.step-counter {
  font-family: 'JetBrains Mono', Menlo, Consolas, monospace;
}

.log-section {
  margin-top: 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.log-title {
  font-size: 13px;
  font-weight: 500;
  color: var(--noads-fg);
  margin-bottom: 4px;
}

.muted {
  color: var(--noads-fg-muted);
  font-size: 12px;
  padding: 8px 0;
}

.loading {
  padding: 32px;
}
</style>
