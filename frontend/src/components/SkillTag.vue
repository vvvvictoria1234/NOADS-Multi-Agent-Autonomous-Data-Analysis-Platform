<template>
  <span class="skill-tag font-mono">/{{ skill }}</span>
</template>

<script setup lang="ts">
defineProps<{ skill: string }>();
</script>

<style scoped>
.skill-tag {
  display: inline-flex;
  padding: 1px 6px;
  border-radius: 3px;
  font-size: 11px;
  background: #f1efe8;
  color: #2c2c2a;
}
</style>
