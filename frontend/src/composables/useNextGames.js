import { ref } from 'vue'
import { useApi } from './useApi'
import { timeZoneOption } from './useSettings'
import { currentLeague } from './useLeague'

// Shared across every table: one request feeds all rows, refreshed when older than this
const MAX_AGE_MS = 5 * 60 * 1000
const LIVE_STATES = ['LIVE', 'CRIT']
// English everywhere, whatever the browser's language; only the time zone follows settings
const LOCALE = 'en-US'

const nextGamesByTeam = ref({})
let loadedAt = 0
let pending = null
// League the cached games belong to; a switch drops them and loads the other league's
let loadedLeague = null

// Row currently hovered on a pointer device: { teamCode, rect }. The game is looked up from the
// cache when rendered, so a refresh while hovering updates the tooltip.
const hovered = ref(null)

const load = () => {
  const league = currentLeague.value.code
  if (league !== loadedLeague) {
    nextGamesByTeam.value = {}
    loadedAt = 0
    loadedLeague = league
  } else if (pending || Date.now() - loadedAt < MAX_AGE_MS) {
    return
  }
  const { fetchData } = useApi()
  const request = fetchData('/teams/next-games', league)
  pending = request
  request
    .then(data => {
      if (data && league === loadedLeague) {
        nextGamesByTeam.value = Object.fromEntries(data.map(game => [game.teamCode, game]))
        loadedAt = Date.now()
      }
    })
    .finally(() => {
      if (pending === request) pending = null
    })
}

const canHover = () => window.matchMedia?.('(hover: hover)').matches ?? false

export function useNextGames() {
  load()

  const nextGameFor = (teamCode) => nextGamesByTeam.value[teamCode] ?? null

  // Mouse hover only: on touch devices a tap opens the player or team page, which shows the next game
  const showNextGame = (event, teamCode) => {
    // Timers are throttled in background tabs, so a hover also refreshes stale data
    load()
    if (!canHover()) return
    hovered.value = { teamCode, rect: event.currentTarget.getBoundingClientRect() }
  }

  const hideNextGame = () => {
    hovered.value = null
  }

  return { nextGameFor, showNextGame, hideNextGame, hovered, refresh: load }
}

// "vs BOS" at home, "@ BOS" away
export const formatOpponent = (game) => `${game.homeGame ? 'vs' : '@'} ${game.opponentTeamCode}`

// Calendar day of a date in the given time zone, for comparing days
const dayKey = (date, timeZone) => date.toLocaleDateString('en-CA', { timeZone })

// "Live now", "Today 7:00 PM", "Tomorrow 7:00 PM" or "Sat, Oct 11, 7:00 PM" in the
// time zone picked in settings (the viewer's own by default)
export const formatGameTime = (game) => {
  if (LIVE_STATES.includes(game.gameState)) return 'Live now'

  const start = game.startTimeUtc ? new Date(game.startTimeUtc) : null
  if (!start || Number.isNaN(start.getTime())) return game.gameDate

  const timeZone = timeZoneOption()
  const time = start.toLocaleTimeString(LOCALE, { hour: 'numeric', minute: '2-digit', timeZone })
  const startDay = dayKey(start, timeZone)
  const today = dayKey(new Date(), timeZone)
  // Next calendar day after today's YYYY-MM-DD, counted in UTC so DST can't skew it
  const tomorrow = new Date(Date.parse(today) + 24 * 60 * 60 * 1000).toISOString().slice(0, 10)
  if (startDay === today) return `Today ${time}`
  if (startDay === tomorrow) return `Tomorrow ${time}`

  const day = start.toLocaleDateString(LOCALE, { weekday: 'short', month: 'short', day: 'numeric', timeZone })
  return `${day}, ${time}`
}

// Narrow version for phone rows: "Live", "Today 7:00 PM", "Tmrw 7:00 PM", "Sat 7:00 PM"
// within the coming week, otherwise "Oct 25"
export const formatGameTimeShort = (game) => {
  if (LIVE_STATES.includes(game.gameState)) return 'Live'

  const start = game.startTimeUtc ? new Date(game.startTimeUtc) : null
  if (!start || Number.isNaN(start.getTime())) return game.gameDate

  const timeZone = timeZoneOption()
  const time = start.toLocaleTimeString(LOCALE, { hour: 'numeric', minute: '2-digit', timeZone })
  const daysAway = Math.round((Date.parse(dayKey(start, timeZone)) - Date.parse(dayKey(new Date(), timeZone))) / (24 * 60 * 60 * 1000))
  if (daysAway === 0) return `Today ${time}`
  if (daysAway === 1) return `Tmrw ${time}`
  if (daysAway < 7) return `${start.toLocaleDateString(LOCALE, { weekday: 'short', timeZone })} ${time}`
  return start.toLocaleDateString(LOCALE, { month: 'short', day: 'numeric', timeZone })
}
