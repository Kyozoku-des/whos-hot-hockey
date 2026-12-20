<template>
  <nav class="league-switch" aria-label="League">
    <router-link
      v-for="option in options"
      :key="option.code"
      :to="leaguePath('/', option.code)"
      :class="['league-btn', { active: league.code === option.code }]"
      :aria-current="league.code === option.code ? 'page' : undefined"
    >
      {{ option.name }}
    </router-link>
  </nav>
</template>

<script setup>
import { LEAGUES, leaguePath, useLeague } from '../composables/useLeague'

const { league } = useLeague()
const options = Object.values(LEAGUES)
</script>

<style scoped>
.league-switch {
  display: flex;
  gap: 0.5rem;
  flex-shrink: 0;
}

.league-btn {
  padding: 0.4rem 0.9rem;
  font-family: var(--font-family);
  font-size: 0.9rem;
  font-weight: bold;
  letter-spacing: calc(1 * var(--tracking));
  color: var(--color-text-primary);
  text-decoration: none;
  background: transparent;
  border: var(--color-border-thick) solid var(--color-control-border);
  border-radius: 4px;
  transition: all 0.2s ease;
}

.league-btn:hover {
  border-color: var(--color-text-secondary);
}

.league-btn:focus-visible {
  outline: none;
  border-color: var(--color-text-secondary);
  box-shadow: 0 0 0 2px color-mix(in srgb, var(--color-text-secondary) 20%, transparent);
}

.league-btn.active {
  background-color: var(--color-text-secondary);
  border-color: var(--color-text-secondary);
  color: #000;
}
</style>
