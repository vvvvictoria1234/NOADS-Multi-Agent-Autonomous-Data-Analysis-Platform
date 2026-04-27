<template>
  <div class="step-card" :class="`status-${step.status}`">
    <div class="head" @click="open = !open">
      <span class="bullet">{{ glyph }}</span>
      <span class="title">
        <span v-if="step.skill" class="skill font-mono">/{{ step.skill }}</span>
        <span class="kind">{{ step.kind }}</span>
        <span v-if="step.header" class="header">{{ step.header }}</span>
      </span>
      <span class="grow" />
      <span v-if="duration" class="dur">{{ duration }}</span>
      <el-icon class="chev" :class="{ rotated: open }"><ArrowDown /></el-icon>
    </div>
    <div v-if="open" class="event-log">
      <div v-for="(ev, idx) in step.events" :key="idx" class="line">
        <span class="ts">{{ formatTs(ev) }}</span>
        <span :class="lineClass(ev)">{{ formatEvent(ev) }}</span>
      </div>
      <div v-if="step.events.length === 0" class="muted">(暂无明细事件)</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { ArrowDown } from '@element-plus/icons-vue';
import type { SseEvent } from '@/types';
import type { StepEntry } from '@/stores/sessionRun';

const props = defineProps<{ step: StepEntry; defaultOpen?: boolean }>();

const open = ref(props.defaultOpen ?? props.step.status !== 'completed');

const glyph = computed(() => {
  switch (props.step.status) {
    case 'completed':
      return '✓';
    case 'running':
      return '•';
    case 'failed':
      return '✗';
    case 'looped':
      return '↻';
    default:
      return '◦';
  }
});

const duration = computed(() => {
  const end = props.step.completedAt ?? Date.now();
  const ms = end - props.step.startedAt;
  if (ms < 1000) return `${ms}ms`;
  const s = Math.floor(ms / 1000);
  if (s < 60) return `${s}s`;
  const m = Math.floor(s / 60);
  const r = s % 60;
  return `${m}分${r}秒`;
});

function lineClass(e: SseEvent) {
  if (e.type === 'tool_error') return 'err';
  if (e.type === 'file_write') return 'fw';
  if (e.type === 'agent_invoke') return 'inv';
  return '';
}

function formatTs(_e: SseEvent) {
  return '';
}

function formatEvent(e: SseEvent): string {
  switch (e.type) {
    case 'agent_invoke': {
      const ev = e as Extract<SseEvent, { type: 'agent_invoke' }>;
      const mode = ev.mode ? ` · mode=${ev.mode}` : '';
      return `▶ invoke ${ev.agent}${mode}`;
    }
    case 'tool_call': {
      const ev = e as Extract<SseEvent, { type: 'tool_call' }>;
      const args = Object.keys(ev.args ?? {}).join(', ');
      return `· ${ev.tool}(${args})`;
    }
    case 'tool_result': {
      const ev = e as Extract<SseEvent, { type: 'tool_result' }>;
      return `← ${ev.tool}: ${shorten(ev.summary, 120)}`;
    }
    case 'tool_error': {
      const ev = e as Extract<SseEvent, { type: 'tool_error' }>;
      return `✗ ${ev.tool}: ${ev.error}`;
    }
    case 'file_write': {
      const ev = e as Extract<SseEvent, { type: 'file_write' }>;
      return `+ ${ev.path}`;
    }
    default:
      return JSON.stringify(e);
  }
}

function shorten(s: string, max: number) {
  return s && s.length > max ? `${s.slice(0, max)}…` : s ?? '';
}
</script>

<style scoped>
.step-card {
  border-left: 3px solid var(--noads-border-strong);
  padding: 8px 14px 10px;
  margin-left: 4px;
  border-radius: 0 var(--noads-radius-sm) var(--noads-radius-sm) 0;
  background: #fdfcf9;
}

.step-card.status-running {
  border-left-color: var(--noads-amber);
  background: #fffaf0;
}

.step-card.status-completed {
  border-left-color: var(--noads-green);
}

.step-card.status-failed {
  border-left-color: var(--noads-red);
  background: #fff5f5;
}

.step-card.status-looped {
  border-left-color: var(--noads-blue);
}

.head {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
}

.bullet {
  font-family: 'JetBrains Mono', Menlo, Consolas, monospace;
  width: 14px;
  text-align: center;
  color: var(--noads-fg);
}

.title {
  display: flex;
  gap: 10px;
  font-size: 13px;
  align-items: center;
}

.skill {
  font-weight: 500;
}

.kind {
  color: var(--noads-fg-muted);
  font-size: 11px;
}

.header {
  color: var(--noads-fg-soft);
}

.grow {
  flex: 1;
}

.dur {
  font-size: 11px;
  color: var(--noads-fg-muted);
}

.chev {
  transition: transform 200ms ease;
}

.chev.rotated {
  transform: rotate(180deg);
}

.event-log {
  margin-top: 8px;
  padding-left: 24px;
  border-top: 0.5px dashed var(--noads-border);
  padding-top: 8px;
  font-family: 'JetBrains Mono', Menlo, Consolas, monospace;
  font-size: 11px;
  line-height: 1.7;
  color: var(--noads-fg-soft);
}

.event-log .ts {
  color: var(--noads-fg-muted);
  margin-right: 4px;
}

.event-log .err {
  color: var(--noads-red);
}

.event-log .fw {
  color: var(--noads-green);
}

.event-log .inv {
  color: var(--noads-blue);
}

.muted {
  color: var(--noads-fg-muted);
}
</style>
