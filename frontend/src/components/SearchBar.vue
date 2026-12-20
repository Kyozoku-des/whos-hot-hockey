<template>
  <div class="search-bar" ref="searchBarRef">
    <div class="search-input-wrapper">
      <input
        ref="inputRef"
        type="text"
        :value="searchQuery"
        autocomplete="off"
        autocapitalize="off"
        autocorrect="off"
        spellcheck="false"
        enterkeyhint="search"
        @input="handleInput"
        @keydown="handleKeydown"
        @focus="isFocused = true"
        placeholder="Search players or teams..."
        class="search-input"
      />
      <PixelIcon name="search" class="search-icon" />
    </div>

    <div v-if="showDropdown" class="search-dropdown">
      <div v-if="!searchStore.isLoaded" class="dropdown-loading">
        Loading search data...
      </div>
      <div v-else-if="searchResults.length === 0" class="dropdown-empty">
        No results found
      </div>
      <div
        v-else
        v-for="(result, index) in searchResults"
        :key="`${result.type}-${result.id}`"
        :class="['dropdown-item', { 'dropdown-item-selected': index === selectedIndex }]"
        @click="selectResult(result)"
        @mouseenter="selectedIndex = index"
      >
        <div class="item-image">
          <img
            v-if="imageFor(result)"
            :src="imageFor(result)"
            :alt="result.name"
            @error="handleImageError"
          />
          <div v-else class="image-placeholder">
            {{ result.type === 'PLAYER' ? '👤' : '🏒' }}
          </div>
        </div>
        <div class="item-info">
          <div class="item-name">{{ result.name }}</div>
          <div class="item-secondary">{{ result.secondaryInfo }}</div>
        </div>
        <div class="item-badge" :class="`badge-${result.type.toLowerCase()}`">
          {{ result.type }}
        </div>
      </div>
      <div v-if="searchStore.isLoaded" class="dropdown-filter-hint" @click="applyFilter">
        Press Enter to filter
      </div>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { useSearchStore } from '../stores/searchStore'
import { useApi } from '../composables/useApi'
import { currentLeague, leaguePath } from '../composables/useLeague'
import PixelIcon from './PixelIcon.vue'

const router = useRouter()
const searchStore = useSearchStore()
const { fetchData } = useApi()

// State
// Starts from the store's query: the table filter outlives this component, so
// coming back from a player or team page must show what is being filtered on
const searchQuery = ref(searchStore.currentQuery)
const searchResults = ref([])
const selectedIndex = ref(-1)
const isFocused = ref(false)
const searchBarRef = ref(null)
const inputRef = ref(null)

// Computed
// Team logos by team code, from the team entries in the search index
const teamLogos = computed(() => new Map(
  searchStore.searchData
    .filter(item => item.type === 'TEAM')
    .map(item => [item.teamCode, item.imageUrl])
))

// Players show their team's logo: headshots are not ours to show
const imageFor = (result) =>
  result.type === 'PLAYER' ? teamLogos.value.get(result.teamCode) : result.imageUrl

const showDropdown = computed(() => {
  return isFocused.value && searchQuery.value.trim() !== ''
})

// Methods
// The index is already in memory, so there is no request to debounce — filtering
// ~800 rows is trivial. Run the dropdown search on the same tick as the table
// filtering so the two never disagree about what the user typed.
// Read the value from the event rather than using v-model: v-model holds back
// updates during IME composition, which mobile keyboards use for all typing,
// so on phones neither the dropdown nor the table filter would react.
const handleInput = (event) => {
  searchQuery.value = event.target.value
  isFocused.value = true
  searchStore.setQuery(searchQuery.value)
  performSearch()
}

const performSearch = () => {
  if (!searchQuery.value.trim()) {
    searchResults.value = []
    return
  }

  searchResults.value = searchStore.searchItems(searchQuery.value)
  selectedIndex.value = -1
}

const handleKeydown = (event) => {
  if (!showDropdown.value) return

  switch (event.key) {
    case 'ArrowDown':
      event.preventDefault()
      selectedIndex.value = Math.min(selectedIndex.value + 1, searchResults.value.length - 1)
      break
    case 'ArrowUp':
      event.preventDefault()
      selectedIndex.value = Math.max(selectedIndex.value - 1, 0)
      break
    case 'Enter':
      event.preventDefault()
      // Open a result only once the user has picked one; otherwise Enter just
      // applies the filter.
      if (searchResults.value[selectedIndex.value]) {
        selectResult(searchResults.value[selectedIndex.value])
      } else {
        applyFilter()
      }
      break
    case 'Escape':
      event.preventDefault()
      clearSearch()
      break
  }
}

const selectResult = (result) => {
  const path = leaguePath(result.type === 'PLAYER'
    ? `/player/${result.id}`
    : `/team/${result.id}`)

  router.push(path)
  closeDropdown()
}

// The table already filters as the user types, so applying the filter only means
// keeping the query, closing the dropdown and dropping focus (which also
// dismisses the keyboard on phones).
const applyFilter = () => {
  inputRef.value?.blur()
  closeDropdown()
}

const closeDropdown = () => {
  // Only close the dropdown, keep the search query and filters
  isFocused.value = false
  searchResults.value = []
  selectedIndex.value = -1
}

const clearSearch = () => {
  // Completely clear search query and filters
  searchQuery.value = ''
  searchStore.setQuery('')
  closeDropdown()
}

const handleClickOutside = (event) => {
  if (searchBarRef.value && !searchBarRef.value.contains(event.target)) {
    closeDropdown()
  }
}

const handleImageError = (event) => {
  event.target.style.display = 'none'
}

// Load search data on mount. The store skips the request when it already holds
// a fresh index, and replaces the cache when the season has rolled over.
onMounted(async () => {
  const league = currentLeague.value.code
  await searchStore.loadSearchData(async () => {
    return await fetchData('/search/all', league)
  }, { league })
  // A query restored from the store needs its results too, or focusing the
  // input would show "No results found"
  performSearch()

  // Add click outside listener
  document.addEventListener('click', handleClickOutside)
})

onUnmounted(() => {
  document.removeEventListener('click', handleClickOutside)
})
</script>

<style scoped>
.search-bar {
  position: relative;
  width: 100%;
  max-width: 500px;
}

.search-input-wrapper {
  position: relative;
  width: 100%;
}

.search-input {
  width: 100%;
  padding: 0.75rem 2.5rem 0.75rem 1rem;
  font-size: 1rem;
  font-family: var(--font-family);
  color: var(--color-text-primary);
  background-color: var(--color-bg-card);
  border: var(--color-border-thick) solid var(--color-control-border);
  border-radius: 8px;
  outline: none;
  transition: all 0.2s ease;
}

.search-input:focus {
  border-color: var(--color-text-secondary);
  box-shadow: 0 0 0 3px color-mix(in srgb, var(--color-text-secondary) 10%, transparent);
}

.search-input::placeholder {
  color: rgba(255, 255, 255, 0.4);
}

.search-icon {
  position: absolute;
  right: 1rem;
  top: 50%;
  transform: translateY(-50%);
  font-size: 1.2rem;
  color: var(--color-text-primary);
  pointer-events: none;
}

.search-dropdown {
  position: absolute;
  top: calc(100% + 0.5rem);
  left: 0;
  right: 0;
  background-color: var(--color-bg-card);
  border: var(--color-border-thick) solid var(--color-line);
  border-radius: 8px;
  max-height: 400px;
  overflow-y: auto;
  z-index: 1000;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.3);
}

.dropdown-loading,
.dropdown-empty {
  padding: 1.5rem;
  text-align: center;
  color: var(--color-text-secondary);
  font-style: italic;
}

.dropdown-item {
  display: flex;
  align-items: center;
  gap: 1rem;
  padding: 0.75rem 1rem;
  cursor: pointer;
  transition: background-color 0.2s ease;
  border-bottom: 1px solid var(--color-line);
}

.dropdown-item:last-child,
.dropdown-item:has(+ .dropdown-filter-hint) {
  border-bottom: none;
}

.dropdown-item:hover,
.dropdown-item-selected {
  background-color: color-mix(in srgb, var(--color-text-secondary) 10%, transparent);
}

.item-image {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  overflow: hidden;
  flex-shrink: 0;
  background-color: rgba(255, 255, 255, 0.05);
  display: flex;
  align-items: center;
  justify-content: center;
}

.item-image img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.image-placeholder {
  font-size: 1.5rem;
}

.item-info {
  flex: 1;
  min-width: 0;
}

.item-name {
  font-weight: 600;
  color: var(--color-text-primary);
  font-size: 1rem;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.item-secondary {
  font-size: 0.85rem;
  color: var(--color-text-secondary);
  margin-top: 0.15rem;
}

.item-badge {
  padding: 0.25rem 0.5rem;
  border-radius: 4px;
  font-size: 0.75rem;
  font-weight: 600;
  text-transform: uppercase;
  flex-shrink: 0;
}

.dropdown-filter-hint {
  position: sticky;
  bottom: 0;
  padding: 0.6rem 1rem;
  text-align: center;
  font-size: 0.85rem;
  color: var(--color-text-secondary);
  background-color: var(--color-bg-card);
  border-top: 1px solid var(--color-line);
  cursor: pointer;
}

.dropdown-filter-hint:hover {
  color: var(--color-text-primary);
}

.badge-player {
  background-color: rgba(59, 130, 246, 0.2);
  color: #60a5fa;
}

.badge-team {
  background-color: rgba(239, 68, 68, 0.2);
  color: #f87171;
}

/* Scrollbar styling */
.search-dropdown::-webkit-scrollbar {
  width: 8px;
}

.search-dropdown::-webkit-scrollbar-track {
  background: rgba(255, 255, 255, 0.05);
  border-radius: 4px;
}

.search-dropdown::-webkit-scrollbar-thumb {
  background: color-mix(in srgb, var(--color-text-secondary) 30%, transparent);
  border-radius: 4px;
}

.search-dropdown::-webkit-scrollbar-thumb:hover {
  background: color-mix(in srgb, var(--color-text-secondary) 50%, transparent);
}

@media (max-width: 768px) {
  .search-bar {
    max-width: 100%;
  }

  .search-dropdown {
    max-height: 300px;
  }

  .item-badge {
    display: none;
  }
}
</style>
