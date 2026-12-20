<template>
  <div class="team-list stat-table stat-table-wide" :style="{ '--stat-cols': isExpanded ? 9 : 6 }">
    <div v-if="loading" class="loading">Loading...</div>
    <div v-else-if="error" class="error">{{ error }}</div>
    <div v-else-if="teams.length === 0" class="empty">No hot teams</div>
    <div v-else class="teams-grid">
      <div
        v-for="(team, index) in teams"
        :key="team.teamCode"
        class="team-item"
        @mouseenter="showNextGame($event, team.teamCode)"
        @mouseleave="hideNextGame"
      >
        <FavoriteToggle :item="teamFavorite(team)" />
        <router-link class="entity-link entity-row-link" :to="`/team/${team.teamCode}`" draggable="false" @click.stop>
          <div class="team-main">
            <TeamLogo :logoUrl="team.logoUrl" :teamCode="team.teamCode" :alt="team.teamName" size="small" />
            <span class="team-name">{{ team.teamName }}</span>
            <NextGameBadge :team-code="team.teamCode" />
          </div>
          <span class="team-stats">
            <span class="stat-item">W: {{ team.wins }}</span>
            <span class="stat-item">L: {{ team.losses }}</span>
            <span class="stat-item">OTL: {{ team.overtimeLosses }}</span>
            <span class="stat-item stat-key" title="Share of available standings points over the last 10 games (or all games played if fewer)">L10 P%: {{ formatPointPercentage(team.last10GamesPointPercentage) }}</span>
            <span class="stat-item" title="Share of available standings points over the full season">Season P%: {{ formatPointPercentage(team.pointPercentage) }}</span>
            <span class="stat-item" title="Season points if the last-10 points per game holds for the games left">Pace: {{ team.projectedPointsLast10 ?? '–' }}</span>
            <span v-if="isExpanded" class="stat-item">PTS: {{ team.points }}</span>
            <span v-if="isExpanded" class="stat-item">Streak: {{ team.currentWinStreak }}</span>
            <!-- Only while the last 10 still covers fewer games: from then on it is always 10 -->
            <span v-if="isExpanded && team.gamesPlayed < LAST_N_GAMES" class="stat-item">GP: {{ team.gamesPlayed }}</span>
          </span>
          <div class="tooltip">
            {{ formatPointPercentage(team.last10GamesPointPercentage) }} PTS%
          </div>
        </router-link>
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, inject, onMounted } from 'vue'
import { useTeamStats } from '../composables/useApi'
import { useSearchStore } from '../stores/searchStore'
import { teamFavorite } from '../composables/useFavorites'
import TeamLogo from './TeamLogo.vue'
import NextGameBadge from './NextGameBadge.vue'
import { useNextGames } from '../composables/useNextGames'
import FavoriteToggle from './FavoriteToggle.vue'

// Games the last-10 figures cover once the team has played that many
const LAST_N_GAMES = 10

const { showNextGame, hideNextGame } = useNextGames()
const { loading, error, getStandings } = useTeamStats()
const searchStore = useSearchStore()
const allTeams = ref([])
const isExpanded = inject('isExpanded', ref(false))

// Filter teams based on search query
const teams = computed(() => {
  const query = searchStore.currentQuery.toLowerCase().trim()
  let filtered = allTeams.value

  if (query) {
    filtered = allTeams.value.filter(team => {
      return team.teamName.toLowerCase().includes(query)
    })
  }

  // Sort by last 10 games point percentage (descending)
  // Teams with null values are sorted to the end
  return filtered.sort((a, b) => {
    if (a.last10GamesPointPercentage == null && b.last10GamesPointPercentage == null) return 0
    if (a.last10GamesPointPercentage == null) return 1
    if (b.last10GamesPointPercentage == null) return -1
    return b.last10GamesPointPercentage - a.last10GamesPointPercentage
  })
})

const loadData = async () => {
  const data = await getStandings()
  if (data) {
    allTeams.value = data
  }
}

const formatPointPercentage = (percentage) => {
  if (percentage == null) return 'N/A'
  // Convert to percentage (0.75 -> 75.0%)
  return (percentage * 100).toFixed(1) + '%'
}

onMounted(() => {
  loadData()
})

</script>

<style scoped>
.team-list {
  width: 100%;
}

.teams-grid {
  display: flex;
  flex-direction: column;
  gap: var(--row-gap);
  padding-right: 1.5rem;
}

.team-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: var(--row-padding);
  background-color: var(--row-bg);
  border: var(--color-border-thick) solid var(--row-border);
  border-radius: 8px;
  cursor: pointer;
  transition: all 0.2s;
  position: relative;
}

.team-item:hover {
  background-color: var(--row-hover-bg);
  transform: translateX(var(--row-hover-shift));
  z-index: 10;
}

.team-main {
  display: flex;
  align-items: center;
  gap: 0.75rem;
  flex: 1;
}

.team-rank {
  color: var(--color-text-primary);
  font-size: 1rem;
  font-weight: bold;
  min-width: 24px;
  text-align: center;
}

.team-name {
  color: var(--color-name);
  font-size: 1rem;
  font-weight: bold;
  flex: 1;
}


.team-stats {
  display: flex;
  gap: 1rem;
  align-items: center;
  flex-wrap: wrap;
}

.stat-item {
  color: var(--color-stat);
  font-size: 0.9rem;
  font-weight: normal;
  white-space: nowrap;
}

.tooltip {
  position: absolute;
  bottom: 100%;
  left: 50%;
  transform: translateX(-50%);
  background-color: white;
  color: black;
  padding: 0.5rem 1rem;
  border-radius: 6px;
  font-size: 0.85rem;
  font-weight: 600;
  white-space: nowrap;
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.2s;
  margin-bottom: 0.5rem;
  z-index: 9999;
  box-shadow: 0 4px 6px rgba(0, 0, 0, 0.3);
}

.team-item:hover .tooltip {
  opacity: 1;
}

.loading,
.error,
.empty {
  text-align: center;
  padding: 2rem;
  color: var(--color-text-secondary);
}
</style>
