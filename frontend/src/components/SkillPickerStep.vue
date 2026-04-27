<template>
  <div>
    <div v-if="store.loading" class="loading">
      <el-skeleton :rows="3" animated />
    </div>
    <div v-else class="skill-grid">
      <div
        v-for="s in store.ordered"
        :key="s.name"
        class="card card-clickable skill-card"
        :class="{ active: modelValue === s.name, recommended: s.name === 'do-all' }"
        @click="$emit('update:modelValue', s.name)"
      >
        <div class="head">
          <span class="name font-mono">/{{ s.name }}</span>
          <span v-if="s.name === 'do-all'" class="badge">推荐</span>
        </div>
        <p class="desc">{{ s.description || META[s.name]?.desc || '一个分析步骤' }}</p>
        <div class="meta">
          <span v-if="s.argument_hint?.length">参数 · {{ s.argument_hint.join(', ') }}</span>
          <span v-if="s.agents_used?.length">agent · {{ s.agents_used.join(' / ') }}</span>
          <span v-if="s.step_count">{{ s.step_count }} 步</span>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted } from 'vue';
import { useSkillCatalogStore } from '@/stores/skillCatalog';

defineProps<{ modelValue: string }>();
defineEmits<{ (e: 'update:modelValue', v: string): void }>();

const store = useSkillCatalogStore();

onMounted(() => store.ensureLoaded().catch(() => {}));

// Fallback descriptions if Python's frontmatter omits them.
const META: Record<string, { desc: string }> = {
  inspect: { desc: '只看一眼数据：schema + 头几行' },
  quality: { desc: '质量打分 + 问题清单' },
  analyze: { desc: '探索性分析：模式 + 洞察' },
  hypothesis: { desc: '生成可证伪的 H0 / H1' },
  visualize: { desc: '出图：自动选合适的可视化' },
  generate: { desc: '产出可独立运行的复现脚本' },
  report: { desc: '把所有产物综合成一份报告' },
  'do-all': { desc: '一条龙：质量 → 分析 → 假设 → 可视化 → 复现 → 报告' },
};
</script>

<style scoped>
.skill-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 12px;
}

.skill-card {
  border: 0.5px solid var(--noads-border);
  position: relative;
  transition: all 200ms ease;
}

.skill-card.active {
  border-color: var(--noads-blue);
  background: var(--noads-blue-bg);
}

.skill-card.recommended:not(.active) {
  border: 1px solid var(--noads-blue);
}

.head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 6px;
}

.name {
  font-size: 14px;
  font-weight: 500;
}

.badge {
  font-size: 10px;
  padding: 1px 7px;
  border-radius: 3px;
  background: var(--noads-blue);
  color: #fff;
}

.desc {
  margin: 0;
  font-size: 12px;
  color: var(--noads-fg-soft);
  line-height: 1.5;
  min-height: 36px;
}

.meta {
  margin-top: 10px;
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  font-size: 11px;
  color: var(--noads-fg-muted);
}
</style>
