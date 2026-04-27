import { defineStore } from 'pinia';
import { computed, ref } from 'vue';
import { projectsApi } from '@/api';
import type { CreateProjectRequest, Project, UpdateProjectRequest } from '@/types';

export const useProjectStore = defineStore('project', () => {
  const projects = ref<Project[]>([]);
  const current = ref<Project | null>(null);
  const loading = ref(false);

  function byId(id: number) {
    if (current.value?.id === id) return current.value;
    return projects.value.find((p) => p.id === id) || null;
  }

  async function fetchAll() {
    loading.value = true;
    try {
      projects.value = await projectsApi.list();
    } finally {
      loading.value = false;
    }
  }

  async function fetchOne(id: number) {
    current.value = await projectsApi.get(id);
    // Keep the list cache in sync if it already has this project.
    const idx = projects.value.findIndex((p) => p.id === id);
    if (idx >= 0) projects.value[idx] = current.value;
    return current.value;
  }

  async function create(input: CreateProjectRequest) {
    const created = await projectsApi.create(input);
    projects.value.unshift(created);
    return created;
  }

  async function update(id: number, input: UpdateProjectRequest) {
    const updated = await projectsApi.update(id, input);
    const idx = projects.value.findIndex((p) => p.id === id);
    if (idx >= 0) projects.value[idx] = updated;
    if (current.value?.id === id) current.value = updated;
    return updated;
  }

  async function remove(id: number) {
    await projectsApi.remove(id);
    projects.value = projects.value.filter((p) => p.id !== id);
    if (current.value?.id === id) current.value = null;
  }

  const total = computed(() => projects.value.length);

  return {
    projects,
    current,
    loading,
    total,
    byId,
    fetchAll,
    fetchOne,
    create,
    update,
    remove,
  };
});
