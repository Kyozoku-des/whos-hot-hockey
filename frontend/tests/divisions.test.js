import test from 'node:test'
import assert from 'node:assert/strict'
import { filterTeams } from '../src/composables/divisions.js'

test('search preserves API order and ranks within the selected division', () => {
  const teams = [
    { teamName: 'Boston Bruins', divisionName: 'Atlantic' },
    { teamName: 'Calgary Flames', divisionName: 'Pacific' },
    { teamName: 'Edmonton Oilers', divisionName: 'Pacific' }
  ]
  assert.equal(filterTeams(teams, 'all', ' oilers ')[0].rank, 3)
  assert.equal(filterTeams(teams, 'Pacific', 'EDM')[0].rank, 2)
  assert.deepEqual(filterTeams(teams, 'Atlantic', 'Oilers'), [])
  assert.equal(filterTeams(teams, 'Pacific', '').length, 2)
})
