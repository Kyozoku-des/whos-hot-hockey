import { computed, onMounted, ref } from 'vue'
import { useTeamStats } from './useApi'
import { useSearchStore } from '../stores/searchStore'
import { filterTeams } from './divisions'

export const useTeamTable = (props, compare) => {
  const { loading, error, getStandings } = useTeamStats()
  const searchStore = useSearchStore()
  const allTeams = ref([])

  onMounted(async () => {
    allTeams.value = await getStandings()
  })

  const teams = computed(() => {
    const filtered = filterTeams(allTeams.value, props.division, searchStore.currentQuery)
    return compare ? filtered.sort(compare) : filtered
  })

  return { loading, error, teams }
}
