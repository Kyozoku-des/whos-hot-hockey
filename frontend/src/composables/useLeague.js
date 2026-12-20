import { computed, ref } from 'vue'

// NHL pages keep their original URLs; every SHL page lives under /shl. The API
// takes the same split as a `league` query parameter that defaults to NHL.
export const LEAGUES = {
  nhl: {
    code: 'nhl',
    name: 'NHL',
    basePath: '',
    // Regulation win; an overtime or shootout win is worth 2 in both leagues
    pointsForWin: 2,
    hasScoreboard: true,
    hasDivisions: true,
    hasGretzky: true
  },
  shl: {
    code: 'shl',
    name: 'SHL',
    basePath: '/shl',
    pointsForWin: 3,
    hasScoreboard: false,
    hasDivisions: false,
    hasGretzky: false
  }
}

const SHL_PATH = /^\/shl(\/|$)/i
const NHL_PATH = /^\/(player\/[^/]+|team\/[^/]+)?\/?$/i

/**
 * League a page belongs to, or null for pages shared by both leagues
 * (settings, tips and so on), which keep whichever league was open before.
 */
export function leagueForPath(path = '') {
  if (SHL_PATH.test(path)) return 'shl'
  if (NHL_PATH.test(path)) return 'nhl'
  return null
}

const initialPath = typeof window !== 'undefined' ? window.location?.pathname : ''
const current = ref(leagueForPath(initialPath) || 'nhl')

export const currentLeague = computed(() => LEAGUES[current.value])

export function setLeague(code) {
  if (code && LEAGUES[code]) current.value = code
}

/** The league's version of a site path: '/' becomes '/shl', '/team/FBK' becomes '/shl/team/FBK'. */
export function leaguePath(path, code = current.value) {
  const base = LEAGUES[code]?.basePath || ''
  if (!base) return path
  return path === '/' ? base : `${base}${path}`
}

/** Adds the league to an API endpoint; NHL is the API default and is left off. */
export function withLeague(endpoint, code = current.value) {
  if (!code || code === 'nhl') return endpoint
  return `${endpoint}${endpoint.includes('?') ? '&' : '?'}league=${encodeURIComponent(code)}`
}

export function useLeague() {
  return {
    league: currentLeague,
    leaguePath: (path) => leaguePath(path),
    setLeague
  }
}
