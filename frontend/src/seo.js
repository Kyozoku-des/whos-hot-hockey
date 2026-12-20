import { TEAM_COLORS } from './themes/teamColors.js'

export const SITE_URL = 'https://whoshothockey.com'
export const SITE_NAME = "Who's Hot Hockey"
export const HOME_TITLE = `NHL Stats, Hot Players & Point Streaks | ${SITE_NAME}`
export const HOME_DESCRIPTION = 'Track NHL scoring leaders, active point streaks, hot players, team standings and winning streaks. Explore player game logs and team rosters.'
export const SHL_HOME_TITLE = `SHL Stats, Hot Players & Point Streaks | ${SITE_NAME}`
export const SHL_HOME_DESCRIPTION = 'Track SHL scoring leaders, active point streaks, hot players, team standings and winning streaks. Explore player game logs and team rosters.'

function normalizeSeoPath(path) {
  const normalized = path.replace(/\/+$/, '').toLowerCase() || '/'
  const team = normalized.match(/^(\/shl)?\/team\/([^/]+)$/)
  return team ? `${team[1] || ''}/team/${team[2].toUpperCase()}` : normalized
}

const isShlPath = (cleanPath) => cleanPath === '/shl' || cleanPath.startsWith('/shl/')

export function installSeoNavigation(router, update = applySeo) {
  return router.afterEach((to, from, failure) => {
    // The initial navigation to / has no matched source route. Later query/hash
    // changes reuse the view and must preserve its loaded entity metadata.
    if (failure || (to.path === from.path && from.matched?.length)) return
    update(routeSeo(to.path))
  })
}

export function routeSeo(path) {
  // Vue Router supplies path without query/hash. Match its case-insensitive routes.
  const cleanPath = normalizeSeoPath(path)
  const canonical = `${SITE_URL}${cleanPath}`
  if (cleanPath === '/') return { title: HOME_TITLE, description: HOME_DESCRIPTION, canonical }
  if (isShlPath(cleanPath)) return shlRouteSeo(cleanPath, canonical)
  if (cleanPath === '/tips') return {
    title: `How to Read NHL Stats & Streaks | ${SITE_NAME}`,
    description: `Learn how to explore NHL scoring leaders, point streaks, recent form, team standings and player game logs on ${SITE_NAME}.`, canonical
  }
  const team = cleanPath.match(/^\/team\/([A-Z]{3})$/)
  if (team && TEAM_COLORS[team[1]]) return entitySeo('team', cleanPath, TEAM_COLORS[team[1]].name)
  // Keep player pages indexable while JavaScript fetches their names and stats.
  if (/^\/player\/\d+$/.test(cleanPath)) return {
    title: `NHL Player Stats & Game Logs | ${SITE_NAME}`,
    description: `Explore NHL player goals, assists, points and game-by-game scoring stats on ${SITE_NAME}.`, canonical
  }
  const label = {
    '/settings': 'Settings', '/feedback': 'Feedback', '/donations': 'Support the Site'
  }[cleanPath] || 'Page Not Found'
  return { title: `${label} | ${SITE_NAME}`, description: HOME_DESCRIPTION, canonical, noindex: true }
}

function shlRouteSeo(cleanPath, canonical) {
  if (cleanPath === '/shl') return { title: SHL_HOME_TITLE, description: SHL_HOME_DESCRIPTION, canonical }
  if (/^\/shl\/player\/\d+$/.test(cleanPath)) return {
    title: `SHL Player Stats & Game Logs | ${SITE_NAME}`,
    description: `Explore SHL player goals, assists, points and game-by-game scoring stats on ${SITE_NAME}.`, canonical
  }
  // Team names arrive with the page's data
  if (/^\/shl\/team\/[A-Z0-9]{2,5}$/.test(cleanPath)) return {
    title: `SHL Team Stats, Roster & Standings | ${SITE_NAME}`,
    description: `Explore SHL team wins, losses, points, roster and season scoring progress on ${SITE_NAME}.`, canonical
  }
  return { title: `Page Not Found | ${SITE_NAME}`, description: SHL_HOME_DESCRIPTION, canonical, noindex: true }
}

export function entitySeo(kind, path, name) {
  const cleanPath = normalizeSeoPath(path)
  const leagueName = isShlPath(cleanPath) ? 'SHL' : 'NHL'
  const label = kind === 'player' ? `${leagueName} Stats & Game Logs` : 'Stats, Roster & Standings'
  const description = kind === 'player'
    ? `Explore ${name} ${leagueName} goals, assists, points and game-by-game stats. Compare season scoring progress on ${SITE_NAME}.`
    : `Explore ${name} wins, losses, points, roster and season scoring progress on ${SITE_NAME}.`
  return { title: `${name} ${label} | ${SITE_NAME}`, description, canonical: `${SITE_URL}${cleanPath}` }
}

export function unavailableEntitySeo(kind, path) {
  return {
    ...routeSeo(path),
    title: `${kind === 'player' ? 'Player' : 'Team'} Unavailable | ${SITE_NAME}`,
    description: `The requested ${isShlPath(normalizeSeoPath(path)) ? 'SHL' : 'NHL'} ${kind} could not be loaded. Explore other player and team stats on ${SITE_NAME}.`,
    noindex: true
  }
}

// Shared by the build-time HTML and runtime updates. URL tags are added only
// when the router knows the current page; the common shell has no page URL.
export function seoTags({ title, description, canonical, noindex = false }) {
  const meta = (attribute, key, content) => ({ attribute, key, content })
  const tags = [
    meta('name', 'description', description),
    meta('name', 'robots', noindex ? 'noindex, follow' : 'index, follow'),
    meta('property', 'og:type', 'website'),
    meta('property', 'og:site_name', SITE_NAME),
    meta('property', 'og:title', title),
    meta('property', 'og:description', description),
    meta('name', 'twitter:card', 'summary'),
    meta('name', 'twitter:title', title),
    meta('name', 'twitter:description', description)
  ]
  if (canonical) tags.push(meta('property', 'og:url', canonical))
  return tags
}

export function applySeo(metadata, doc = document) {
  doc.title = metadata.title
  for (const { attribute, key, content } of seoTags(metadata)) {
    let element = doc.head.querySelector(`meta[${attribute}="${key}"]`)
    if (!element) {
      element = doc.createElement('meta')
      element.setAttribute(attribute, key)
      doc.head.appendChild(element)
    }
    element.setAttribute('content', content)
  }
  if (metadata.canonical) {
    let link = doc.head.querySelector('link[rel="canonical"]')
    if (!link) {
      link = doc.createElement('link')
      link.setAttribute('rel', 'canonical')
      doc.head.appendChild(link)
    }
    link.setAttribute('href', metadata.canonical)
  }
}
