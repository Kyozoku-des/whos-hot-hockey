import { ref } from 'vue'
import { withLeague } from './useLeague.js'

// Relative by default: nginx (prod) and the Vite dev server both proxy /api to
// the backend, so the bundle is not baked against a specific host. VITE_API_BASE_URL
// must be supplied at BUILD time (Vite inlines import.meta.env), not at runtime,
// and must already include the /api suffix. Requests carry the league of the
// page that makes them; pass a league code to pin one instead.
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api'

export function useApi() {
  const loading = ref(false)
  const error = ref(null)
  // HTTP status of the last response; null when the request never got one.
  const status = ref(null)

  const fetchData = async (endpoint, league) => {
    loading.value = true
    error.value = null
    status.value = null

    try {
      const response = await fetch(`${API_BASE_URL}${withLeague(endpoint, league)}`)
      status.value = response.status
      if (!response.ok) {
        throw new Error(`HTTP error! status: ${response.status}`)
      }
      const data = await response.json()
      return data
    } catch (e) {
      error.value = e.message
      console.error('API fetch error:', e)
      return null
    } finally {
      loading.value = false
    }
  }

  return {
    loading,
    error,
    status,
    fetchData
  }
}

// Immutable comparison shared across player pages. A failed request can retry
// on the next visit without affecting the player's own loading or error state.
let gretzkyPoints
export const getGretzkyPoints = () => {
  gretzkyPoints ??= useApi().fetchData('/players/gretzky-1985-86', 'nhl').then(points => {
    if (!points) gretzkyPoints = null
    return points || []
  })
  return gretzkyPoints
}

// Specific API hooks for different data types
export function usePlayerStats() {
  const { loading, error, status, fetchData } = useApi()

  const getTopScorers = async () => {
    const data = await fetchData(`/players/standings`)
    return data || []
  }

  const getPlayerStreaks = async () => {
    const data = await fetchData(`/players/point-streaks`)
    return data || []
  }

  const getHottestPlayers = async () => {
    const data = await fetchData(`/players/hot`)
    return data || []
  }

  const getPlayerDetails = async (playerId) => {
    return await fetchData(`/players/${playerId}`)
  }

  const getPlayerGameLog = async (playerId, season = null) => {
    const endpoint = season
      ? `/players/${playerId}/game-log?season=${season}`
      : `/players/${playerId}/game-log`
    const data = await fetchData(endpoint)
    return data || []
  }

  // Team games the player sat out since their first game for the team
  const getPlayerMissedGames = async (playerId, season = null) => {
    const endpoint = season
      ? `/players/${playerId}/missed-games?season=${season}`
      : `/players/${playerId}/missed-games`
    const data = await fetchData(endpoint)
    return data || []
  }

  return {
    loading,
    error,
    status,
    getTopScorers,
    getPlayerStreaks,
    getHottestPlayers,
    getPlayerDetails,
    getPlayerGameLog,
    getPlayerMissedGames
  }
}

export function useTeamStats() {
  const { loading, error, status, fetchData } = useApi()

  const getStandings = async () => {
    const data = await fetchData(`/teams/standings`)
    return data || []
  }

  const getTeamWinStreaks = async () => {
    const data = await fetchData(`/teams/win-streaks`)
    return data || []
  }

  const getTeamLoseStreaks = async () => {
    const data = await fetchData(`/teams/loss-streaks`)
    return data || []
  }

  const getTeamDetails = async (teamCode) => {
    return await fetchData(`/teams/${teamCode}`)
  }

  const getTeamGameLog = async (teamCode, season = null) => {
    const endpoint = season
      ? `/teams/${teamCode}/game-log?season=${season}`
      : `/teams/${teamCode}/game-log`
    const data = await fetchData(endpoint)
    return data || []
  }

  return {
    loading,
    error,
    status,
    getStandings,
    getTeamWinStreaks,
    getTeamLoseStreaks,
    getTeamDetails,
    getTeamGameLog
  }
}

export function useGameScores() {
  const { loading, error, fetchData } = useApi()

  // Today's games while any is live, otherwise the latest day with finished games
  const getLatestScoreboard = async () => {
    const data = await fetchData(`/games/latest`)
    return data || { gameDate: null, live: false, games: [] }
  }

  return {
    loading,
    error,
    getLatestScoreboard
  }
}

export function useWatchlist() {
  const { loading, error, fetchData } = useApi()

  // Players and teams whose recent form stands out, highest score first
  const getWatchlist = async () => {
    const data = await fetchData(`/watchlist`)
    return data || { season: null, items: [] }
  }

  return {
    loading,
    error,
    getWatchlist
  }
}
