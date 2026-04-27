import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import { skillsApi } from '@/api';
import type { AgentSummary, SkillSummary } from '@/types';

/**
 * Skill / Agent metadata is static on the backend (loaded from filesystem
 * at process start). We fetch once per page session and reuse — much faster
 * than per-route lookups, and the backend already caches behind a 60s TTL.
 */
export const useSkillCatalogStore = defineStore('skillCatalog', () => {
  const skills = ref<SkillSummary[]>([]);
  const agents = ref<AgentSummary[]>([]);
  const loaded = ref(false);
  const loading = ref(false);

  async function ensureLoaded() {
    if (loaded.value || loading.value) return;
    loading.value = true;
    try {
      const [s, a] = await Promise.all([skillsApi.list(), skillsApi.agents()]);
      skills.value = s ?? [];
      agents.value = a ?? [];
      loaded.value = true;
    } finally {
      loading.value = false;
    }
  }

  function bySkillName(name: string) {
    return skills.value.find((s) => s.name === name) || null;
  }

  function byAgentName(name: string) {
    return agents.value.find((a) => a.name === name) || null;
  }

  // The handful of skills we want to surface as "primary" cards in the
  // NewSession step 2. Order matches frontend-pages.md §7 mock.
  const PROMINENT_ORDER = ['inspect', 'quality', 'analyze', 'hypothesis',
                            'visualize', 'generate', 'report', 'do-all'] as const;

  const ordered = computed<SkillSummary[]>(() => {
    const map = new Map(skills.value.map((s) => [s.name, s]));
    const out: SkillSummary[] = [];
    for (const n of PROMINENT_ORDER) {
      const s = map.get(n);
      if (s) {
        out.push(s);
        map.delete(n);
      }
    }
    for (const s of map.values()) out.push(s);
    return out;
  });

  return { skills, agents, loaded, loading, ordered, ensureLoaded, bySkillName, byAgentName };
});
