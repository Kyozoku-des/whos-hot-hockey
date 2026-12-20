<template>
  <div class="game-log-graph">
    <h3 class="graph-title">{{ graphTitle }}</h3>
    <GraphModeToggle />
    <div class="chart-wrapper">
      <Line v-if="hasData" :data="combinedChartData" :options="chartOptions" :plugins="[tapToggleTooltip]" />
      <div v-else class="no-data">No game log data available</div>
    </div>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { getGretzkyPoints } from '../composables/useApi'
import { currentLeague } from '../composables/useLeague'
import GraphModeToggle from './GraphModeToggle.vue'
import { useGraphMode, toCumulative, projectionMarker, tooltipColorBox, tooltipLabelColor, tapTooltipEvents, tapToggleTooltip, graphLineColors, GAME_INDEX_MODE } from '../composables/useGraphMode'
import { useIsMobile } from '../composables/useIsMobile'
import { useSettings, themeFontFamily } from '../composables/useSettings'
import { Line } from 'vue-chartjs'
import {
  Chart as ChartJS,
  CategoryScale,
  LinearScale,
  PointElement,
  LineElement,
  Title,
  Tooltip,
  Legend
} from 'chart.js'

ChartJS.register(
  CategoryScale,
  LinearScale,
  PointElement,
  LineElement,
  Title,
  Tooltip,
  Legend
)

const props = defineProps({
  currentSeasonData: {
    type: Array,
    default: () => []
  },
  previousSeasonData: {
    type: Array,
    default: () => []
  },
  // Season id the previous-season data was fetched for, e.g. "20242025".
  // Labels derive from it so they always match the data actually shown.
  previousSeason: {
    type: String,
    default: ''
  },
  // Regular-season length and the current season's on-pace points, from the API
  seasonGames: {
    type: Number,
    default: 82
  },
  projectedPoints: {
    type: Number,
    default: null
  }
})

const previousSeasonStart = computed(() => Number(props.previousSeason.slice(0, 4)))

const previousSeasonLabel = computed(() =>
  `${previousSeasonStart.value}-${previousSeasonStart.value + 1}`
)

const currentSeasonLabel = computed(() =>
  `${previousSeasonStart.value + 1}-${previousSeasonStart.value + 2}`
)

const { graphMode } = useGraphMode()
const isCumulative = computed(() => graphMode.value === 'cumulative')

// Phones get a compact chart: no axis titles, smaller text, left-aligned legend
const { isMobile } = useIsMobile()
const { theme } = useSettings()
const fontFamily = computed(() => themeFontFamily(theme.value))
const tickFontSize = computed(() => (isMobile.value ? 9 : 12))

const graphTitle = computed(() =>
  isCumulative.value
    ? 'Season Points - Season Comparison'
    : 'Points Per Game - Season Comparison'
)

// A game the player sat out has no stats: null leaves a gap in the line
const statOrGap = (game, stat) => (game.missed ? null : game[stat] || 0)

// Lines have no dots, so a game between two gaps would not show at all: give it one
const isolatedGameDot = (ctx) => {
  const data = ctx.dataset.data
  const i = ctx.dataIndex
  return data[i] != null && data[i - 1] == null && data[i + 1] == null ? 2 : 0
}

// Check if we have any data
const hasData = computed(() => {
  return (props.currentSeasonData && props.currentSeasonData.length > 0) ||
         (props.previousSeasonData && props.previousSeasonData.length > 0)
})

const comparisonPoints = ref([])
onMounted(async () => {
  // An NHL season record; SHL seasons are 52 games and scored differently
  if (currentLeague.value.hasGretzky) comparisonPoints.value = await getGretzkyPoints()
})

const combinedChartData = computed(() => {
  // Determine max game count (full season length, or longest available)
  const maxGames = Math.max(
    props.seasonGames,
    comparisonPoints.value.length,
    props.currentSeasonData?.length || 0,
    props.previousSeasonData?.length || 0
  )

  // Create labels (1 to season length)
  const labels = Array.from({ length: maxGames }, (_, i) => i + 1)

  const datasets = []

  // Add previous season data (if available)
  if (props.previousSeasonData && props.previousSeasonData.length > 0) {
    const previousPoints = props.previousSeasonData.map(game => statOrGap(game, 'points'))
    const previousGoals = props.previousSeasonData.map(game => statOrGap(game, 'goals'))
    const previousAssists = props.previousSeasonData.map(game => statOrGap(game, 'assists'))
    datasets.push({
      label: `${previousSeasonLabel.value} (Previous)`,
      data: isCumulative.value ? toCumulative(previousPoints) : previousPoints,
      points: previousPoints,
      totals: toCumulative(previousPoints),
      goals: previousGoals,
      assists: previousAssists,
      missed: props.previousSeasonData.map(game => Boolean(game.missed)),
      borderColor: graphLineColors.value.previous,
      backgroundColor: graphLineColors.value.previousFill,
      borderWidth: 2,
      tension: 0.1,
      pointRadius: isolatedGameDot,
      pointHoverRadius: 0,
      borderDash: [5, 5] // Dashed line for previous season
    })
  }

  // Add current season data (if available)
  if (props.currentSeasonData && props.currentSeasonData.length > 0) {
    const currentPoints = props.currentSeasonData.map(game => statOrGap(game, 'points'))
    const currentGoals = props.currentSeasonData.map(game => statOrGap(game, 'goals'))
    const currentAssists = props.currentSeasonData.map(game => statOrGap(game, 'assists'))
    datasets.push({
      label: `${currentSeasonLabel.value} (Current)`,
      data: isCumulative.value ? toCumulative(currentPoints) : currentPoints,
      points: currentPoints,
      totals: toCumulative(currentPoints),
      goals: currentGoals,
      assists: currentAssists,
      missed: props.currentSeasonData.map(game => Boolean(game.missed)),
      borderColor: graphLineColors.value.line,
      backgroundColor: graphLineColors.value.fill,
      borderWidth: 3,
      tension: 0.1,
      pointRadius: isolatedGameDot,
      pointHoverRadius: 0
    })
  }

  if (comparisonPoints.value.length) {
    const points = comparisonPoints.value
    const totals = toCumulative(points)
    datasets.push({
      label: 'Gretzky 1985-86',
      // Shown from the legend: at 215 points it would flatten most players' lines.
      // The legend's choice outlasts mode switches, as vue-chartjs matches datasets by label.
      hidden: true,
      data: isCumulative.value ? totals : points,
      points,
      totals,
      borderColor: graphLineColors.value.comparison,
      backgroundColor: graphLineColors.value.comparison,
      borderWidth: 2,
      borderDash: [2, 3],
      tension: 0.1,
      pointRadius: 0,
      pointHoverRadius: 0
    })
  }

  // Season total the current pace leads to, at the last game of the season
  if (isCumulative.value && props.projectedPoints != null && props.currentSeasonData?.length > 0) {
    datasets.push(projectionMarker(props.projectedPoints, maxGames))
  }

  return {
    labels,
    datasets
  }
})

const chartOptions = computed(() => ({
  responsive: true,
  maintainAspectRatio: false,
  ...(isMobile.value ? { events: tapTooltipEvents } : {}),
  // Index mode that keeps games the player missed, see GAME_INDEX_MODE
  interaction: {
    mode: GAME_INDEX_MODE,
    intersect: false
  },
  plugins: {
    legend: {
      display: true,
      position: 'top',
      align: isMobile.value ? 'start' : 'center',
      labels: {
        color: '#ffffff',
        // Small solid squares in the line color, even for the dashed previous-season line
        boxWidth: 8,
        boxHeight: 8,
        generateLabels: (chart) =>
          ChartJS.defaults.plugins.legend.labels.generateLabels(chart).map(item => ({
            ...item,
            fillStyle: item.strokeStyle,
            lineWidth: 0,
            lineDash: []
          })),
        padding: isMobile.value ? 8 : 15,
        font: {
          family: fontFamily.value,
          size: isMobile.value ? 10 : 12
        }
      }
    },
    tooltip: {
      mode: GAME_INDEX_MODE,
      position: GAME_INDEX_MODE,
      intersect: false,
      titleFont: {
        family: fontFamily.value,
        size: 13
      },
      bodyFont: {
        family: fontFamily.value,
        size: 12
      },
      ...tooltipColorBox,
      // The on-pace marker only has a value at the last game
      filter: (item) => item.raw != null || item.dataset.missed?.[item.dataIndex],
      callbacks: {
        labelColor: tooltipLabelColor,
        title: (context) => {
          return `Game ${context[0].label}`
        },
        label: (context) => {
          const gameIndex = context.dataIndex
          const dataset = context.dataset
          if (dataset.projected) {
            return `Projected points: ${context.raw}P`
          }
          if (dataset.missed?.[gameIndex]) {
            return `${dataset.label}: Did not play`
          }
          const points = dataset.points?.[gameIndex] ?? 0
          const total = dataset.totals?.[gameIndex] ?? 0

          const breakdown = dataset.goals ? `${dataset.goals[gameIndex]}G, ${dataset.assists[gameIndex]}A, ` : ''
          const stats = `${breakdown}${points}P (Total: ${total}P)`
          // Stats go on their own line on phones so the tooltip fits the screen
          return isMobile.value ? [dataset.label, stats] : `${dataset.label}: ${stats}`
        }
      }
    }
  },
  scales: {
    x: {
      title: {
        display: !isMobile.value,
        text: 'Game Number',
        color: '#ffffff',
        font: {
          family: fontFamily.value,
          size: 14,
          weight: 'bold'
        }
      },
      ticks: {
        color: '#ffffff',
        maxTicksLimit: isMobile.value ? 8 : 20,
        font: {
          family: fontFamily.value,
          size: tickFontSize.value
        }
      },
      grid: {
        color: 'rgba(255, 255, 255, 0.1)'
      }
    },
    y: {
      title: {
        display: !isMobile.value,
        text: isCumulative.value ? 'Total Points' : 'Points',
        color: '#ffffff',
        font: {
          family: fontFamily.value,
          size: 14,
          weight: 'bold'
        }
      },
      ticks: {
        color: '#ffffff',
        // Totals climb past 100, so only force single steps per game
        stepSize: isCumulative.value ? undefined : 1,
        precision: 0,
        font: {
          family: fontFamily.value,
          size: tickFontSize.value
        }
      },
      grid: {
        color: 'rgba(255, 255, 255, 0.1)'
      },
      beginAtZero: true,
      // Headroom so the highest points don't touch the top of the chart
      grace: '10%'
    }
  }
}))
</script>

<style scoped>
.game-log-graph {
  width: 100%;
  padding: 1.5rem;
  background: var(--color-bg-card);
  border-radius: 8px;
}

.graph-title {
  font-size: 1.5rem;
  font-weight: 700;
  color: var(--color-text-primary);
  text-align: center;
  margin-bottom: 1.5rem;
}

.chart-wrapper {
  height: 400px;
  position: relative;
}

.no-data {
  display: flex;
  align-items: center;
  justify-content: center;
  height: 100%;
  color: var(--color-text-secondary);
  font-style: italic;
  font-size: 1.1rem;
}

@media (max-width: 768px) {
  .chart-wrapper {
    height: 300px;
  }

  /* The mode toggle already says what the graph shows */
  .graph-title {
    display: none;
  }
}
</style>
