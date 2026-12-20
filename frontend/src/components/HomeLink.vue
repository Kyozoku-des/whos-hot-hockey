<template>
  <router-link :to="leaguePath('/')" class="home-link">&lt; Home</router-link>
</template>

<script setup>
import { leaguePath } from '../composables/useLeague'
</script>

<style scoped>
.home-link {
  color: var(--color-text-secondary);
  font-size: 0.9rem;
}

.home-link:hover {
  color: var(--color-text-primary);
}
</style>
