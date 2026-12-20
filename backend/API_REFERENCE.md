# Who's Hot Hockey - API Reference

Base URL: `http://localhost:8080`

All endpoints are `GET` and return JSON. The `season` query parameter is optional on every endpoint and defaults to the league's active season when omitted. Format: `YYYYYYYY` (e.g., `20242025`).

Every endpoint also takes an optional `league` query parameter: `nhl` (the default) or `shl`, in any letter case. The same season id names a different season in each league (`?league=shl&season=20262027` is the 2026-27 SHL season), and player ids and team codes are only unique within a league: SHL players use SHL's own ids and SHL teams their SHL codes (`FBK`, `SAIK`, `HV71`). An unknown league is a 400 with `"parameter": "league"`. `/api/games/latest` has no SHL scoreboard and returns an empty one for `shl`; `/api/players/gretzky-1985-86` ignores the league.

Numeric fields are `null` when the data job has not computed them yet.

---

## Search

### GET /api/search/all

Returns the full search index for one season: every team followed by every player.
`imageUrl` is the team's logo for team entries and `null` for players.

- **Query params**: `season` (optional)
- **Description**: Clients fetch this once, cache it, and filter locally for autocomplete — there is no server-side query parameter. `season` on the envelope identifies which season the index belongs to, so a cached copy can be invalidated when the season rolls over; it is deliberately not repeated on each result.
- **Size**: ~800 entries, ~146 KB raw / ~16 KB gzipped. Responses are gzipped (`server.compression.enabled`).

**Example response:**
```json
{
  "season": "20252026",
  "count": 2,
  "results": [
    {
      "type": "TEAM",
      "id": "EDM",
      "name": "Edmonton Oilers",
      "secondaryInfo": "EDM",
      "teamCode": "EDM",
      "imageUrl": "https://assets.nhle.com/logos/nhl/svg/EDM_light.svg"
    },
    {
      "type": "PLAYER",
      "id": "8478402",
      "name": "Connor McDavid",
      "secondaryInfo": "C",
      "teamCode": "EDM",
      "imageUrl": null
    }
  ]
}
```

---

## Players

The three list endpoints below return the same player row:

```json
{
  "playerId": 8478402,
  "firstName": "Connor",
  "lastName": "McDavid",
  "fullName": "Connor McDavid",
  "positionCode": "C",
  "teamCode": "EDM",
  "teamLogoUrl": "https://assets.nhle.com/logos/nhl/svg/EDM_light.svg",
  "gamesPlayed": 60,
  "goals": 30,
  "assists": 50,
  "points": 80,
  "pointsPerGame": 1.33,
  "plusMinus": 12,
  "pointsPerLastNGames": 2.1,
  "currentPointStreak": 12,
  "currentPointlessStreak": 0
}
```

- `pointsPerLastNGames` — points per game over the player's last 10 games (fewer if they have played fewer).
- `currentPointStreak` / `currentPointlessStreak` — consecutive most-recent games with / without a point; at most one of them is non-zero.

### GET /api/players/standings

All players for the season, ordered by `points` descending.

- **Query params**: `season` (optional)

### GET /api/players/point-streaks

Players with an active point streak (`currentPointStreak > 0`), ordered by streak length descending.

- **Query params**: `season` (optional)

### GET /api/players/hot

Players ordered by recent form: `pointsPerLastNGames` descending. Players without a value are left out.

- **Query params**: `season` (optional)

### GET /api/players/{playerId}

Player detail. Same fields as the player row above, plus:

- `seasonGames` — regular-season games per team (84 from 2026-27, 82 before; shortened seasons excepted).
- `projectedPoints` — points the player is on pace for: `points / gamesPlayed × seasonGames`, rounded. `null` before their first game.

- **Path params**: `playerId` (int) - NHL player ID
- **Query params**: `season` (optional)
- **Errors**: `404` `{ "error": "Player not found", "playerId": 8478402 }` when the player has no row for the season.

### GET /api/players/{playerId}/game-log

Player game-by-game log for a season, ordered by `gameNumber` ascending.

- **Path params**: `playerId` (int) - NHL player ID
- **Query params**: `season` (optional)

**Season scoping**: `season` (e.g. `20242025`) selects any season present in the database, including
past seasons loaded with the backfill (see `README.md`, "Backfilling a past season"). Omitted, it
defaults to the active season. A season that was never loaded, or one the player/team has no games
in, returns `200` with an empty list `[]` — never an error or zeroed rows.

**Example response:**
```json
[
  {
    "gameId": 2024020015,
    "gameDate": "2024-10-10",
    "opponentTeamCode": "TOR",
    "homeGame": true,
    "goals": 1,
    "assists": 2,
    "points": 3,
    "plusMinus": 2,
    "shots": 4,
    "timeOnIce": 1265,
    "gameWon": true,
    "gameNumber": 1
  }
]
```

`timeOnIce` is in seconds. `gameWon` is `null` until the team's result for that game has been loaded.

---

## Teams

The three list endpoints below return the same team row:

```json
{
  "teamCode": "WPG",
  "teamName": "Winnipeg Jets",
  "logoUrl": "https://assets.nhle.com/logos/nhl/svg/WPG_light.svg",
  "gamesPlayed": 60,
  "wins": 40,
  "losses": 15,
  "overtimeLosses": 5,
  "points": 85,
  "pointPercentage": 0.708,
  "goalsFor": 210,
  "goalsAgainst": 150,
  "goalDifferential": 60,
  "conferenceName": "Western",
  "divisionName": "Central",
  "currentWinStreak": 7,
  "currentLossStreak": 0,
  "last10GamesPointPercentage": 0.8,
  "last10GamesPPG": 1.6
}
```

- `currentLossStreak` counts overtime losses as losses.
- `last10GamesPointPercentage` = points / (games × 2) over the last 10 games; `last10GamesPPG` = points per game over the same games.

### GET /api/teams/standings

All 32 teams, ordered by `points` descending.

- **Query params**: `season` (optional)

### GET /api/teams/win-streaks

Teams with an active win streak (`currentWinStreak > 0`), ordered by streak length descending.

- **Query params**: `season` (optional)

### GET /api/teams/loss-streaks

Teams with an active loss streak (`currentLossStreak > 0`), ordered by streak length descending.

- **Query params**: `season` (optional)

### GET /api/teams/{teamCode}

Team detail: the team row above plus the season's roster, `seasonGames` and `projectedPoints` (same meaning as on player detail).

- **Path params**: `teamCode` (string) - Three-letter team code (e.g., `EDM`, `TOR`)
- **Query params**: `season` (optional)
- **Errors**: `404` `{ "error": "Team not found", "teamCode": "XYZ" }` when the team has no row for the season.

**Example `roster` entry:**
```json
{
  "playerId": 8478402,
  "fullName": "Connor McDavid",
  "positionCode": "C",
  "teamCode": "EDM",
  "goals": 32,
  "assists": 68,
  "points": 100
}
```

### GET /api/teams/{teamCode}/game-log

Team game results for a season, ordered by `gameDate` descending.

- **Path params**: `teamCode` (string) - Team code
- **Query params**: `season` (optional), `league` (optional)

**Season scoping**: same as the player game log above.

`points` is the standings points the game earned under its league's rules: 2 for an NHL win, 3 for
an SHL regulation win, 2 for an SHL overtime or shootout win, 1 for an overtime or shootout loss and
0 for a regulation loss.

**Example response:**
```json
[
  {
    "gameId": 2024020015,
    "gameDate": "2024-10-10",
    "opponentTeamCode": "TOR",
    "homeGame": true,
    "goalsFor": 4,
    "goalsAgainst": 2,
    "won": true,
    "overtimeLoss": false,
    "gameType": "2",
    "gameNumber": 1,
    "points": 2
  }
]
```

### GET /api/teams/next-games

Each team's next unfinished regular-season or playoff game, ordered by `teamCode`. A game in
progress counts (`gameState` `LIVE`/`CRIT`), so a team playing right now shows its current opponent.
Teams with no game left are omitted.

- **Query params**: `season` (optional)

**Example response:**
```json
[
  {
    "teamCode": "TOR",
    "opponentTeamCode": "BOS",
    "homeGame": false,
    "gameDate": "2026-10-11",
    "startTimeUtc": "2026-10-11T23:00:00Z",
    "gameState": "FUT"
  }
]
```

---

## Games

### GET /api/games/latest

Scores for the homepage ticker. Returns today's games while any game is in progress (`live: true`),
otherwise the most recent day with finished games. Games are ordered by start time and goals in the
order scored; shootout goals are not included. Every player credited with a point carries two flags:

- `streakExtended`: the player also had a point in their previous game of the season.
- `hot`: the player's points per game over the last ten games is at least
  `scoreboard.hot-points-per-game` (default `1.5`).

Takes no parameters. Before any game has been played the response is
`{ "gameDate": null, "live": false, "games": [] }`.

**Example response:**
```json
{
  "gameDate": "2026-10-09",
  "live": false,
  "games": [
    {
      "gameId": 2026020066,
      "gameState": "OFF",
      "startTimeUtc": "2026-10-09T23:00:00Z",
      "awayTeamCode": "SEA",
      "awayScore": 6,
      "homeTeamCode": "DET",
      "homeScore": 3,
      "lastPeriodType": "REG",
      "goals": [
        {
          "goalNumber": 1,
          "period": 1,
          "periodType": "REG",
          "timeInPeriod": "09:19",
          "teamCode": "DET",
          "awayScore": 0,
          "homeScore": 1,
          "strength": "pp",
          "scorer": { "playerId": 8478042, "name": "V. Arvidsson", "streakExtended": true, "hot": false },
          "assists": [
            { "playerId": 8482078, "name": "L. Raymond", "streakExtended": false, "hot": true },
            { "playerId": 8481542, "name": "M. Seider", "streakExtended": false, "hot": false }
          ]
        }
      ]
    }
  ]
}
```

---

## Watchlist

### GET /api/watchlist

Players and teams whose form over their last ten games (fewer early in the season) stands out, for
the homepage's second ticker. Recent form is compared with three baselines:

| `rule` | Baseline | Needs |
| --- | --- | --- |
| `LAST_SEASON` | The same player's points per game, or team's point percentage, last season | 20+ games last season |
| `EARLIER_THIS_SEASON` | The same rate in this season's games before the recent ones | 10+ earlier games |
| `LEAGUE` | The league rate this season: forwards and defensemen separately, all teams together | — |

Each comparison gets a `score`: the difference in standard deviations of a ten-game average. A
player's points per game is treated as a Poisson rate (`(recent − baseline) / √(baseline / games)`,
with the baseline at least 0.15) and a team's point percentage as a proportion
(`(recent − baseline) / √(p(1 − p) / games)`, with `p` the baseline clamped to .25–.75). Because every
rule is on the same scale, a player or team is listed **once**, under the comparison with the highest
score, and players and teams are ranked together.

- Only comparisons scoring at least `watchlist.min-score` (default 2.0) count.
- Players need 5+ games this season; goalies are left out. Teams need 5+ games.
- `LEAGUE` lists players only upward. Below the league rate is where depth players always are, so it
  says nothing about their form. Teams are listed both ways.
- At most `watchlist.max-players` (12) players and `watchlist.max-teams` (4) teams.

- **Query params**: `season` (optional)

**Example response:**
```json
{
  "season": "20262027",
  "items": [
    {
      "type": "TEAM",
      "id": "ANA",
      "name": "Anaheim Ducks",
      "teamCode": "ANA",
      "direction": "UP",
      "rule": "LAST_SEASON",
      "recent": 0.875,
      "baseline": 0.402,
      "recentGames": 8,
      "score": 2.73
    },
    {
      "type": "PLAYER",
      "id": "8480012",
      "name": "Elias Pettersson",
      "teamCode": "VAN",
      "direction": "DOWN",
      "rule": "LAST_SEASON",
      "recent": 0.2,
      "baseline": 1.02,
      "recentGames": 10,
      "score": 2.57
    }
  ]
}
```

`id` is the NHL player ID for players and the team code for teams. `recent` and `baseline` are points
per game for players and point percentage for teams. The last-season rule needs that season loaded
(see "Backfilling a past season" in `README.md`); without it, the other two rules still apply.

---

## Status

### GET /api/status

When the data job last finished syncing current-season stats, shown in the site footer as
"Stats last updated". Moved forward by every full sync and every game-time poll that ran to the
end; a sync that failed or was skipped for another writer leaves it unchanged. Players skipped
within a finished sync keep their previous row and do not hold it back.

`statsUpdatedAt` is an ISO-8601 UTC instant, or `null` before the first sync has finished.
Each league is synced on its own, so `?league=shl` reports the last SHL sync.

**Example response:**
```json
{ "statsUpdatedAt": "2026-10-14T18:05:12.345Z" }
```

---

## Error Responses

| Status | Meaning | Body |
|--------|---------|------|
| 400 | A parameter has the wrong type (e.g. a non-numeric `playerId`, an unknown `league`) | `{ "error": "Invalid parameter", "detail": "..." }` |
| 404 | Unknown player or team for the season | `{ "error": "Player not found", "playerId": ... }` / `{ "error": "Team not found", "teamCode": "..." }` |
| 404 | Unknown path | `{ "error": "Not found", "path": "..." }` |
| 500 | Internal server error | `{ "error": "Internal server error" }` |
