export const DIVISION_FILTERS = [
  { value: 'all', label: 'All', title: 'All teams' },
  ...['Atlantic', 'Metropolitan', 'Central', 'Pacific'].map(name => ({
    value: name, label: name, title: `${name} Division`
  }))
]

export const filterTeams = (teams, division, search) => {
  const query = search.trim().toLowerCase()
  // Keep the API's tiebreakers and rank within the division before searching.
  return teams
    .filter(team => division === 'all' || team.divisionName === division)
    .map((team, index) => ({ ...team, rank: index + 1 }))
    .filter(team => team.teamName.toLowerCase().includes(query))
}
