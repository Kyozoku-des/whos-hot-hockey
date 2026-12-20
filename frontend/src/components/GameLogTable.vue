<template>
  <div ref="tableScroll" class="table-scroll themed-scroll" :style="{ maxHeight: tableMaxHeight }">
    <table class="game-log-table">
      <thead>
        <tr>
          <th>Date</th>
          <th v-for="column in columns" :key="column">{{ column }}</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="game in newestFirst" :key="game.gameId" :class="{ 'missed-game': game.missed }">
          <td>{{ formatDate(game.gameDate) }}</td>
          <template v-if="team">
            <td>{{ game.homeGame ? 'vs' : '@' }} {{ game.opponentTeamCode }}</td>
            <td>{{ game.won ? 'W' : game.overtimeLoss ? 'OTL' : 'L' }} {{ game.goalsFor }}–{{ game.goalsAgainst }}</td>
          </template>
          <template v-else-if="game.missed">
            <td v-for="column in 4" :key="column" title="Did not play">–</td>
          </template>
          <template v-else>
            <td>{{ game.goals }}</td>
            <td>{{ game.assists }}</td>
            <td>{{ game.points }}</td>
            <td>{{ game.timeOnIce }}</td>
          </template>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<script setup>
import { computed, ref, onMounted, onBeforeUnmount } from 'vue'

const props = defineProps({
  games: { type: Array, required: true },
  team: Boolean
})

const columns = computed(() => props.team ? ['Opponent', 'Result'] : ['Goals', 'Assists', 'Points', 'Time On Ice'])
const newestFirst = computed(() => [...props.games].sort((a, b) => b.gameDate.localeCompare(a.gameDate)))

const tableScroll = ref(null)
const tableMaxHeight = ref('none')
// Re-measures when row heights change after the first paint (late web font,
// text wrapping on narrow screens, rotation), not only on window resize
let tableResizeObserver = null

// Show the latest VISIBLE_GAMES rows; the rest are reached by scrolling the table
const VISIBLE_GAMES = 5
const updateTableMaxHeight = () => {
  const rows = tableScroll.value?.querySelectorAll('tbody tr')
  if (!rows || rows.length <= VISIBLE_GAMES) {
    tableMaxHeight.value = 'none'
    return
  }
  tableMaxHeight.value = `${rows[VISIBLE_GAMES].offsetTop}px`
}

const formatDate = (dateString) => {
  if (!dateString) return 'N/A'
  const date = new Date(dateString)
  return date.toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric', timeZone: 'UTC' })
}

onMounted(() => {
  updateTableMaxHeight()
  const table = tableScroll.value?.querySelector('table')
  if (table) {
    tableResizeObserver = new ResizeObserver(updateTableMaxHeight)
    tableResizeObserver.observe(table)
  }
})

onBeforeUnmount(() => {
  tableResizeObserver?.disconnect()
})
</script>

<style scoped>
.table-scroll {
  overflow: auto;
}

.game-log-table {
  width: 100%;
  border-collapse: collapse;
}

.game-log-table th {
  /* Header stays visible while the rows scroll */
  position: sticky;
  top: 0;
  background-color: var(--color-bg-dark);
  color: var(--color-text-secondary);
  padding: 0.75rem;
  text-align: left;
  font-weight: 700;
}

.game-log-table tbody tr {
  border-bottom: 1px solid var(--color-line);
}

.game-log-table td {
  padding: 0.75rem;
}

.game-log-table .missed-game td {
  color: var(--color-muted);
}

@media (max-width: 768px) {
  .game-log-table {
    font-size: 0.8rem;
    letter-spacing: calc(1 * var(--tracking));
  }

  .game-log-table th,
  .game-log-table td {
    padding: 0.5rem 0.35rem;
  }
}
</style>
