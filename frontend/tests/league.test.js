import assert from 'node:assert/strict'
import test from 'node:test'
import { createRouter, createMemoryHistory } from 'vue-router'
import { LEAGUES, currentLeague, leagueForPath, leaguePath, setLeague, withLeague } from '../src/composables/useLeague.js'
import { entitySeo, routeSeo, unavailableEntitySeo, SHL_HOME_TITLE, SITE_URL } from '../src/seo.js'
import { createSpaRoutes } from '../scripts/search-assets.js'
import { PAGE_ROUTES } from '../src/router/routes.js'

test('league comes from the /shl prefix and shared pages keep the open league', () => {
  for (const path of ['/shl', '/shl/', '/SHL/player/42', '/shl/team/FBK']) assert.equal(leagueForPath(path), 'shl', path)
  for (const path of ['/', '/player/8478402', '/team/BOS', '/team/bos/']) assert.equal(leagueForPath(path), 'nhl', path)
  for (const path of ['/settings', '/tips', '/feedback', '/missing', '/shlx', '/team/BOS/extra']) {
    assert.equal(leagueForPath(path), null, path)
  }
})

test('league paths and API endpoints', () => {
  assert.equal(leaguePath('/', 'nhl'), '/')
  assert.equal(leaguePath('/player/1', 'nhl'), '/player/1')
  assert.equal(leaguePath('/', 'shl'), '/shl')
  assert.equal(leaguePath('/team/FBK', 'shl'), '/shl/team/FBK')
  assert.equal(withLeague('/players/hot', 'nhl'), '/players/hot')
  assert.equal(withLeague('/players/hot', 'shl'), '/players/hot?league=shl')
  assert.equal(withLeague('/players/1/game-log?season=20252026', 'shl'), '/players/1/game-log?season=20252026&league=shl')
})

test('setLeague ignores unknown and shared pages', () => {
  setLeague('shl')
  assert.equal(currentLeague.value, LEAGUES.shl)
  setLeague(null)
  assert.equal(currentLeague.value, LEAGUES.shl)
  setLeague('khl')
  assert.equal(currentLeague.value, LEAGUES.shl)
  setLeague('nhl')
  assert.equal(currentLeague.value, LEAGUES.nhl)
})

test('SHL wins are worth three points', () => {
  assert.equal(LEAGUES.shl.pointsForWin, 3)
  assert.equal(LEAGUES.nhl.pointsForWin, 2)
  assert.equal(LEAGUES.shl.hasScoreboard, false)
})

test('SHL routes resolve and survive navigation with the guard the app installs', async () => {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: PAGE_ROUTES.map(route => ({ ...route, component: {} }))
  })
  router.beforeEach(to => { setLeague(leagueForPath(to.path)) })
  await router.push('/shl/team/fbk')
  assert.equal(router.currentRoute.value.name, 'ShlTeam')
  assert.equal(currentLeague.value.code, 'shl')
  await router.push('/settings')
  assert.equal(currentLeague.value.code, 'shl', 'settings keeps the league')
  await router.push('/player/8478402')
  assert.equal(currentLeague.value.code, 'nhl')
  await router.push('/shl')
  assert.equal(router.currentRoute.value.name, 'ShlHome')
  setLeague('nhl')
})

test('SHL pages carry SHL metadata and canonical URLs', () => {
  assert.equal(routeSeo('/shl').title, SHL_HOME_TITLE)
  assert.equal(routeSeo('/SHL/').canonical, SITE_URL + '/shl')
  assert.equal(routeSeo('/shl/team/fbk').canonical, SITE_URL + '/shl/team/FBK')
  assert.match(routeSeo('/shl/player/42').title, /^SHL Player/)
  assert.ok(!routeSeo('/shl/team/HV71').noindex)
  assert.equal(routeSeo('/shl/unknown').noindex, true)
  assert.match(entitySeo('player', '/shl/player/42', 'Test Player').title, /Test Player SHL Stats/)
  assert.match(entitySeo('player', '/player/8478402', 'Connor McDavid').title, /Connor McDavid NHL Stats/)
  assert.match(unavailableEntitySeo('team', '/shl/team/XYZ').description, /requested SHL team/)
})

test('nginx serves the SHL pages', () => {
  const matcher = new RegExp(createSpaRoutes().match(/location ~\* "(.*?)"/)[1], 'i')
  for (const path of ['/shl', '/shl/', '/SHL/team/fbk', '/shl/player/42']) assert.ok(matcher.test(path), path)
  for (const path of ['/shl/missing', '/shl/team', '/shl/team/FBK/extra']) assert.ok(!matcher.test(path), path)
})
