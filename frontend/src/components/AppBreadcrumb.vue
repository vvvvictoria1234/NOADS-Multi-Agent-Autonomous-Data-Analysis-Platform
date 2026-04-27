<template>
  <nav class="breadcrumb">
    <template v-for="(item, idx) in items" :key="idx">
      <router-link v-if="item.to" :to="item.to" class="crumb-link">{{ item.label }}</router-link>
      <span v-else class="crumb">{{ item.label }}</span>
      <span v-if="idx < items.length - 1" class="sep">/</span>
    </template>
  </nav>
</template>

<script setup lang="ts">
defineProps<{ items: { label: string; to?: string }[] }>();
</script>

<style scoped>
.breadcrumb {
  height: 36px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 32px;
  background: #fff;
  border-bottom: 0.5px solid var(--noads-border);
  font-size: 12px;
  color: var(--noads-fg-soft);
}

.crumb-link {
  color: var(--noads-fg-soft);
  text-decoration: none;
}

.crumb-link:hover {
  color: var(--noads-fg);
}

.crumb {
  color: var(--noads-fg);
}

.sep {
  color: var(--noads-fg-muted);
}
</style>
