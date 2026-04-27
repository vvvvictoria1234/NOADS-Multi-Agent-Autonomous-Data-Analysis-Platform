<template>
  <router-view v-slot="{ Component }">
    <transition name="fade" mode="out-in">
      <component :is="Component" />
    </transition>
  </router-view>
</template>

<script setup lang="ts">
// Root shell. Real layout is per-route via /layouts/AppLayout.vue, so this
// stays minimal — just the transition wrapper that runs on every navigation.
</script>
