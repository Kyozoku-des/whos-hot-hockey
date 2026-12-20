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
import { computed } from 'vue'
import GraphModeToggle from './GraphModeToggle.vue'
import { useGraphMode, toCumulative, projectionMarker, tooltipColorBox, tooltipLabelColor, tapTooltipEvents, tapToggleTooltip, graphLineColors } from '../composables/useGraphMode'
import { useIsMobile } from '../composables/useIsMobile'
import { currentLeague } from '../composables/useLeague'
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

// Check if we have any data
const hasData = computed(() => {
  return (props.currentSeasonData && props.currentSeasonData.length > 0) ||
         (props.previousSeasonData && props.previousSeasonData.length > 0)
})

// Calculate points per game and cumulative points
const calculatePointsData = (gameData) => {
  let cumulativePoints = 0
  const pointsPerGame = []
  const cumulativeArray = []

  gameData.forEach(game => {
    // The API counts each game under its league's rules (an SHL regulation win
    // is 3 points, an overtime win 2); older responses lack it
    let gamePoints = game.points
    if (!Number.isFinite(gamePoints)) {
      if (game.won) {
        gamePoints = currentLeague.value.pointsForWin
      } else if (game.overtimeLoss) {
        gamePoints = 1 // OT/SO loss = 1 point
      } else {
        gamePoints = 0 // Regulation loss = 0 points
      }
    }

    cumulativePoints += gamePoints
    pointsPerGame.push(gamePoints)
    cumulativeArray.push(cumulativePoints)
  })

  return { pointsPerGame, cumulativePoints: cumulativeArray }
}

// Combine both seasons into one chart with two datasets
const combinedChartData = computed(() => {
  // Determine max game count (full season length, or longest available)
  const maxGames = Math.max(
    props.seasonGames,
    props.currentSeasonData?.length || 0,
    props.previousSeasonData?.length || 0
  )

  // Create labels (1 to season length)
  const labels = Array.from({ length: maxGames }, (_, i) => i + 1)

  const datasets = []

  // Add previous season data (if available)
  if (props.previousSeasonData && props.previousSeasonData.length > 0) {
    const previousData = calculatePointsData(props.previousSeasonData)
    datasets.push({
      label: `${previousSeasonLabel.value} (Previous)`,
      data: isCumulative.value ? previousData.cumulativePoints : previousData.pointsPerGame,
      pointsPerGame: previousData.pointsPerGame, // Store for tooltip
      borderColor: graphLineColors.value.previous,
      backgroundColor: graphLineColors.value.previousFill,
      borderWidth: 2,
      tension: 0.1,
      pointRadius: 0,
      pointHoverRadius: 0,
      borderDash: [5, 5], // Dashed line for previous season
      cumulativePoints: previousData.cumulativePoints // Store for tooltip
    })
  }

  // Add current season data (if available)
  if (props.currentSeasonData && props.currentSeasonData.length > 0) {
    const currentData = calculatePointsData(props.currentSeasonData)
    datasets.push({
      label: `${currentSeasonLabel.value} (Current)`,
      data: isCumulative.value ? currentData.cumulativePoints : currentData.pointsPerGame,
      pointsPerGame: currentData.pointsPerGame, // Store for tooltip
      borderColor: graphLineColors.value.line,
      backgroundColor: graphLineColors.value.fill,
      borderWidth: 3,
      tension: 0.1,
      pointRadius: 0,
      pointHoverRadius: 0,
      cumulativePoints: currentData.cumulativePoints // Store for tooltip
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
  interaction: {
    mode: 'index',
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
      mode: 'index',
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
      filter: (item) => item.raw != null,
      callbacks: {
        labelColor: tooltipLabelColor,
        title: (context) => {
          return `Game ${context[0].label}`
        },
        label: (context) => {
          if (context.dataset.projected) {
            return `Projected points: ${context.raw} pts`
          }
          const gameIndex = context.dataIndex
          const points = context.dataset.pointsPerGame?.[gameIndex] || 0
          const cumulative = context.dataset.cumulativePoints?.[gameIndex] || 0
          const stats = `${points} pts (Total: ${cumulative} pts)`
          // Stats go on their own line on phones so the tooltip fits the screen
          return isMobile.value ? [context.dataset.label, stats] : `${context.dataset.label}: ${stats}`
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
        text: isCumulative.value ? 'Total Points' : 'Points (0, 1, 2)',
        color: '#ffffff',
        font: {
          family: fontFamily.value,
          size: 14,
          weight: 'bold'
        }
      },
      ticks: {
        color: '#ffffff',
        stepSize: isCumulative.value ? undefined : 1,
        precision: 0,
        callback: (value) => (Number.isInteger(value) ? value : ''),
        font: {
          family: fontFamily.value,
          size: tickFontSize.value
        }
      },
      grid: {
        color: 'rgba(255, 255, 255, 0.1)'
      },
      beginAtZero: true,
      // Headroom so the lines don't touch the top of the chart: per game
      // stops just above a regulation win, the season total gets 5% extra
      max: isCumulative.value ? undefined : currentLeague.value.pointsForWin + 0.25,
      grace: isCumulative.value ? '5%' : 0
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
