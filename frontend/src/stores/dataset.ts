import { defineStore } from 'pinia';
import { ref } from 'vue';
import { datasetsApi } from '@/api';
import type { Dataset } from '@/types';

interface ProjectGroup {
  projectId: number;
  items: Dataset[];
  loaded: boolean;
}

export const useDatasetStore = defineStore('dataset', () => {
  // Keyed by projectId so different ProjectView tabs don't fight each other.
  const groups = ref<Record<number, ProjectGroup>>({});
  const loading = ref(false);

  async function fetchForProject(projectId: number, force = false) {
    const existing = groups.value[projectId];
    if (existing?.loaded && !force) return existing.items;
    loading.value = true;
    try {
      const items = await datasetsApi.listForProject(projectId);
      groups.value[projectId] = { projectId, items, loaded: true };
      return items;
    } finally {
      loading.value = false;
    }
  }

  async function upload(projectId: number, file: File, onProgress?: (pct: number) => void) {
    const created = await datasetsApi.upload(projectId, file, onProgress);
    const grp = groups.value[projectId];
    if (grp) grp.items.unshift(created);
    return created;
  }

  function listFor(projectId: number): Dataset[] {
    return groups.value[projectId]?.items ?? [];
  }

  return { groups, loading, fetchForProject, upload, listFor };
});
