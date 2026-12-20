package com.whoshothockey.datajob.service.shl;

import com.whoshothockey.datajob.dto.SeasonDto;
import com.whoshothockey.datajob.dto.nhlapi.GameDto;
import com.whoshothockey.datajob.dto.nhlapi.PlayerGameLogDto;
import com.whoshothockey.datajob.dto.nhlapi.PlayerStandingDto;
import com.whoshothockey.datajob.dto.shl.ShlBoxScoreDto;
import com.whoshothockey.datajob.dto.shl.ShlLayoutInfoDto;
import com.whoshothockey.datajob.dto.shl.ShlScheduleDto;
import com.whoshothockey.datajob.dto.shl.ShlStandingsDto;
import com.whoshothockey.datajob.exception.PlayerStatisticsException;
import com.whoshothockey.datajob.model.PlayerStatistics;
import com.whoshothockey.datajob.model.TeamGameIndex;
import com.whoshothockey.datajob.service.BackfillLockService;
import com.whoshothockey.datajob.service.GameLogWriter;
import com.whoshothockey.datajob.service.IngestionFailures;
import com.whoshothockey.datajob.service.SeasonDataWriter;
import com.whoshothockey.datajob.service.StatisticsCalculationService;
import com.whoshothockey.datajob.service.SyncStatusRecorder;
import com.whoshothockey.domain.League;
import com.whoshothockey.domain.entity.GameLog;
import com.whoshothockey.domain.entity.Player;
import com.whoshothockey.domain.entity.Team;
import com.whoshothockey.domain.entity.TeamGame;
import com.whoshothockey.domain.repository.GameLogRepository;
import com.whoshothockey.domain.repository.TeamGameRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Ingests SHL seasons from the shl.se site API into the same tables as the NHL, under SHL season
 * keys ({@code "SHL-20262027"}, see {@link League}).
 * <p>
 * One sync of a season:
 * <ol>
 *   <li>fetches the schedule and the league table, and writes team games, next games and teams
 *       (last-10 form and streaks are computed from the stored team games, since the SHL table
 *       has neither);</li>
 *   <li>fetches the box score of every completed game whose player lines are not stored yet (every
 *       completed game on a full sync), and rewrites each player who appears in one from their
 *       stored games plus the new lines.</li>
 * </ol>
 * A box score that fails is not stored, so the next sync fetches it again. Every write goes
 * through the existing writers, each one short transaction, under the season's advisory lock.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShlSyncService {

    /** Box scores exist from 2023/24; earlier seasons cannot be ingested. */
    public static final String FIRST_SEASON = "20232024";

    private final ShlApiService shlApiService;
    private final SeasonDataWriter seasonDataWriter;
    private final GameLogWriter gameLogWriter;
    private final GameLogRepository gameLogRepository;
    private final TeamGameRepository teamGameRepository;
    private final StatisticsCalculationService statisticsCalculationService;
    private final BackfillLockService seasonLock;
    private final SyncStatusRecorder syncStatus;

    /**
     * What one sync did.
     *
     * @param seasonKey      storage key of the season
     * @param games          completed games in the schedule
     * @param boxScores      box scores fetched and written
     * @param failedGames    box scores that failed and wait for the next sync
     * @param players        players written
     * @param skippedPlayers players that could not be written
     */
    public record SyncOutcome(String seasonKey, int games, int boxScores, int failedGames, int players,
                              int skippedPlayers) {
        public boolean complete() {
            return failedGames == 0 && skippedPlayers == 0;
        }
    }

    /** The season chosen to sync and its schedule, fetched while choosing. */
    record SeasonSchedule(ShlLayoutInfoDto.Ssgt ssgt, List<ShlScheduleDto.Game> games) {}

    /**
     * Syncs the current SHL regular season and makes it the SHL's active season.
     *
     * @param full refetch every completed game's box score, picking up corrections, instead of
     *             only those not stored yet
     * @return what was done, or empty when another writer holds the season
     */
    public Optional<SyncOutcome> syncCurrentSeason(boolean full) {
        SeasonSchedule current = currentSeason(shlApiService.getSeasons());
        String seasonId = ShlMapper.seasonId(current.ssgt().getSeason());
        SeasonDto season = new SeasonDto();
        season.setId(seasonId);
        seasonDataWriter.activateSeason(League.SHL, season);
        Optional<SyncOutcome> outcome = sync(current, full);
        outcome.ifPresent(done -> syncStatus.statsSynced(League.SHL));
        return outcome;
    }

    /**
     * Ingests a past (or the current) SHL regular season without changing the active season.
     *
     * @param seasonId plain season id, e.g. {@code "20242025"}
     * @return what was done, or empty when another writer holds the season
     * @throws IllegalArgumentException when the SHL has no box scores for that season
     */
    public Optional<SyncOutcome> backfillSeason(String seasonId) {
        return backfillSeason(findSeason(seasonId));
    }

    /**
     * Ingests a regular season found with {@link #findSeason} without changing the active season.
     *
     * @param ssgt the season's index entry
     * @return what was done, or empty when another writer holds the season
     */
    public Optional<SyncOutcome> backfillSeason(ShlLayoutInfoDto.Ssgt ssgt) {
        return sync(new SeasonSchedule(ssgt, shlApiService.getSchedule(ssgt)), true);
    }

    /**
     * Finds an SHL regular season in the season index.
     *
     * @param seasonId plain season id, e.g. {@code "20242025"}
     * @return its index entry
     * @throws IllegalArgumentException for a malformed id, a season before box scores began or one
     *                                  the index does not list
     */
    public ShlLayoutInfoDto.Ssgt findSeason(String seasonId) {
        if (seasonId == null || !seasonId.matches("\\d{8}")
                || Integer.parseInt(seasonId.substring(4)) != Integer.parseInt(seasonId.substring(0, 4)) + 1) {
            throw new IllegalArgumentException("SHL season must look like 20242025, got '" + seasonId + "'");
        }
        if (seasonId.compareTo(FIRST_SEASON) < 0) {
            throw new IllegalArgumentException("SHL box scores start with " + FIRST_SEASON + "; cannot load " + seasonId);
        }
        return ShlMapper.regularSeasonsLatestFirst(shlApiService.getSeasons()).stream()
                .filter(ssgt -> seasonId.equals(ShlMapper.seasonId(ssgt.getSeason())))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("The SHL lists no regular season " + seasonId));
    }

    /**
     * The latest regular season that has started, or the latest one when none has: between
     * seasons the next season is listed before its first game, and the finished season stays the
     * one worth showing until then.
     */
    SeasonSchedule currentSeason(List<ShlLayoutInfoDto.Ssgt> index) {
        List<ShlLayoutInfoDto.Ssgt> seasons = ShlMapper.regularSeasonsLatestFirst(index);
        if (seasons.isEmpty()) {
            throw new IllegalStateException("The SHL season index lists no SHL regular season");
        }
        SeasonSchedule latest = new SeasonSchedule(seasons.getFirst(), shlApiService.getSchedule(seasons.getFirst()));
        if (seasons.size() == 1 || latest.games().stream().anyMatch(ShlSyncService::completed)) {
            return latest;
        }
        SeasonSchedule previous = new SeasonSchedule(seasons.get(1), shlApiService.getSchedule(seasons.get(1)));
        return previous.games().stream().anyMatch(ShlSyncService::completed) ? previous : latest;
    }

    private static boolean completed(ShlScheduleDto.Game game) {
        return ShlMapper.gameState(game.getState()).isCompleted();
    }

    private Optional<SyncOutcome> sync(SeasonSchedule season, boolean full) {
        String seasonKey = League.SHL.seasonKey(ShlMapper.seasonId(season.ssgt().getSeason()));
        SyncOutcome[] outcome = new SyncOutcome[1];
        boolean ran = seasonLock.runExclusively(seasonKey, () -> outcome[0] = syncLocked(seasonKey, season, full));
        if (!ran) {
            log.warn("[shl] Season {} is being written by another job; skipping this sync", seasonKey);
            return Optional.empty();
        }
        return Optional.of(outcome[0]);
    }

    private SyncOutcome syncLocked(String seasonKey, SeasonSchedule season, boolean full) {
        Instant started = Instant.now();
        List<GameDto> games = season.games().stream()
                .map(ShlMapper::toGameDto)
                .filter(Objects::nonNull)
                .toList();
        List<GameDto> completed = games.stream().filter(game -> game.getGameState().isCompleted()).toList();
        Map<Long, String> uuidById = season.games().stream()
                .filter(game -> game.getUuid() != null && ShlMapper.toGameDto(game) != null)
                .collect(Collectors.toMap(game -> ShlMapper.gameId(game.getUuid()), ShlScheduleDto.Game::getUuid,
                        (first, second) -> first));
        Set<Long> overtimeGames = ShlMapper.overtimeGameIds(games);

        // Teams and team games first, so player game logs resolve gameWon
        writeTeams(seasonKey, season.ssgt().getSsgtUuid(), games, overtimeGames);

        Map<Long, List<GameLog>> storedByPlayer = gameLogRepository.findBySeasonId(seasonKey).stream()
                .collect(Collectors.groupingBy(GameLog::getPlayerId));
        Set<Long> storedGames = storedByPlayer.values().stream()
                .flatMap(List::stream)
                .map(GameLog::getGameId)
                .collect(Collectors.toSet());

        // New lines by player, then game; a later game's line decides the player's name and team
        Map<Long, Map<Long, ShlMapper.PlayerLine>> newLines = new LinkedHashMap<>();
        int fetched = 0;
        int failed = 0;
        for (GameDto game : completed.stream()
                .filter(game -> full || !storedGames.contains(game.getId()))
                .sorted(Comparator.comparing(GameDto::getStartTimeUTC))
                .toList()) {
            try {
                ShlBoxScoreDto boxScore = shlApiService.getBoxScore(uuidById.get(game.getId()));
                List<ShlMapper.PlayerLine> lines = ShlMapper.playerLines(boxScore, game);
                if (lines.isEmpty()) {
                    // Box scores can lag the final horn; not stored, so the next sync asks again
                    log.info("[shl] Box score of game {} has no player lines yet", game.getId());
                    failed++;
                    continue;
                }
                for (ShlMapper.PlayerLine line : lines) {
                    newLines.computeIfAbsent(line.playerId(), id -> new LinkedHashMap<>()).put(game.getId(), line);
                }
                fetched++;
            } catch (RuntimeException e) {
                IngestionFailures.rethrowIfFatal(e);
                log.warn("[shl] Box score of game {} failed; retrying next sync: {}", game.getId(), e.getMessage());
                failed++;
            }
        }

        TeamGameIndex teamGames = TeamGameIndex.of(teamGameRepository.findBySeasonId(seasonKey));
        int written = 0;
        int skipped = 0;
        for (Map.Entry<Long, Map<Long, ShlMapper.PlayerLine>> entry : newLines.entrySet()) {
            try {
                writePlayer(seasonKey, entry.getValue().values(), storedByPlayer.getOrDefault(entry.getKey(), List.of()),
                        teamGames);
                written++;
            } catch (RuntimeException | PlayerStatisticsException e) {
                IngestionFailures.rethrowIfFatal(e);
                log.warn("[shl] Skipping player {} in season {}: {}", entry.getKey(), seasonKey, e.getMessage());
                skipped++;
            }
        }

        SyncOutcome outcome = new SyncOutcome(seasonKey, completed.size(), fetched, failed, written, skipped);
        log.info("[shl] {} sync of {} done in {}s: {} completed games, {} box scores ({} pending), {} players ({} skipped)",
                full ? "Full" : "Incremental", seasonKey, Duration.between(started, Instant.now()).toSeconds(),
                outcome.games(), outcome.boxScores(), outcome.failedGames(), outcome.players(), outcome.skippedPlayers());
        return outcome;
    }

    private void writeTeams(String seasonKey, String ssgtUuid, List<GameDto> games, Set<Long> overtimeGames) {
        Map<String, List<GameDto>> byTeam = new HashMap<>();
        for (GameDto game : games) {
            byTeam.computeIfAbsent(game.getHomeTeam().getAbbrev(), code -> new ArrayList<>()).add(game);
            byTeam.computeIfAbsent(game.getAwayTeam().getAbbrev(), code -> new ArrayList<>()).add(game);
        }
        byTeam.forEach((teamCode, teamSchedule) -> gameLogWriter.writeTeamGames(teamCode, seasonKey, teamSchedule));

        List<ShlStandingsDto.Row> standings = shlApiService.getStandings(ssgtUuid);
        Map<String, List<TeamGame>> teamGames = teamGameRepository.findBySeasonId(seasonKey).stream()
                .sorted(Comparator.comparing(TeamGame::getGameNumber))
                .collect(Collectors.groupingBy(TeamGame::getTeamCode));
        List<Team> teams = standings.stream()
                .filter(row -> row.getId() != null)
                .map(row -> ShlMapper.toTeam(row, seasonKey, teamGames.getOrDefault(row.getId(), List.of()), overtimeGames))
                .toList();
        seasonDataWriter.writeTeams(teams);
    }

    private void writePlayer(String seasonKey, Iterable<ShlMapper.PlayerLine> newLines, List<GameLog> stored,
                             TeamGameIndex teamGames) throws PlayerStatisticsException {
        Map<Long, PlayerGameLogDto> byGame = new HashMap<>();
        for (GameLog log : stored) {
            byGame.put(log.getGameId(), ShlMapper.fromStored(log));
        }
        ShlMapper.PlayerLine latest = null;
        Set<Long> newGames = new HashSet<>();
        for (ShlMapper.PlayerLine line : newLines) {
            byGame.put(line.gameLog().getGameId(), line.gameLog());
            newGames.add(line.gameLog().getGameId());
            if (latest == null || line.gameLog().getGameDate().compareTo(latest.gameLog().getGameDate()) >= 0) {
                latest = line;
            }
        }
        List<PlayerGameLogDto> gameLogs = ShlMapper.mostRecentFirst(byGame.values());

        // No expected total to check against: the SHL publishes none per player
        PlayerStatistics statistics = statisticsCalculationService.calculatePlayerStatistics(
                new PlayerStandingDto(), gameLogs);
        Player player = Player.builder()
                .id(new Player.PlayerId(latest.playerId(), seasonKey))
                .firstName(latest.firstName())
                .lastName(latest.lastName())
                .positionCode(latest.positionCode())
                .teamCode(latest.teamCode())
                .gamesPlayed(statistics.gamesPlayed())
                .points(statistics.points())
                .goals(statistics.goals())
                .assists(statistics.assists())
                .pointsPerGame(statistics.pointsPerGame())
                .plusMinus(statistics.plusMinus())
                .currentPointStreak(statistics.currentPointStreak())
                .currentPointlessStreak(statistics.currentPointlessStreak())
                .pointsPerLastNGames(statistics.pointsPerLastNGames())
                .lastUpdated(statistics.lastUpdated())
                .build();
        seasonDataWriter.writePlayer(player, gameLogs, teamGames);
    }
}
