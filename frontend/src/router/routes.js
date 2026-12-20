// Public page routes are shared with the generated nginx configuration.
// Keep the catch-all client-only so unknown URLs retain HTTP 404 on direct loads.
export const PAGE_ROUTES = [
  { path: '/', name: 'Home' },
  { path: '/player/:id', name: 'Player' },
  { path: '/team/:id', name: 'Team' },
  // SHL pages reuse the NHL views; the league comes from the /shl prefix
  { path: '/shl', name: 'ShlHome' },
  { path: '/shl/player/:id', name: 'ShlPlayer' },
  { path: '/shl/team/:id', name: 'ShlTeam' },
  { path: '/settings', name: 'Settings' },
  { path: '/feedback', name: 'Feedback' },
  { path: '/donations', name: 'Donations' },
  { path: '/tips', name: 'Tips' }
]
