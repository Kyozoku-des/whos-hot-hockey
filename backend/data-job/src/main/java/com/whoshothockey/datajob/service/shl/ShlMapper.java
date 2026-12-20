package com.whoshothockey.datajob.service.shl;

import com.whoshothockey.datajob.dto.nhlapi.GameDto;
import com.whoshothockey.datajob.dto.nhlapi.GameState;
import com.whoshothockey.datajob.dto.nhlapi.PlayerGameLogDto;
import com.whoshothockey.datajob.dto.shl.ShlBoxScoreDto;
import com.whoshothockey.datajob.dto.shl.ShlLayoutInfoDto;
import com.whoshothockey.datajob.dto.shl.ShlScheduleDto;
import com.whoshothockey.datajob.dto.shl.ShlStandingsDto;
import com.whoshothockey.datajob.model.BackfillRequest;
import com.whoshothockey.domain.League;
import com.whoshothockey.domain.entity.GameLog;
import com.whoshothockey.domain.entity.Team;
import com.whoshothockey.domain.entity.TeamGame;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Maps SHL site API data onto the model the NHL ingestion already writes, so SHL games, teams and
 * players go through the same writers, statistics and API.
 * <ul>
 *   <li>Game ids: the base-36 value of the ten-character game uuid. Deterministic, needs no lookup,
 *       and far above NHL game ids (which are around 2·10⁹).</li>
 *   <li>Player ids: the StatNet player id from the box score.</li>
 *   <li>Team codes: StatNet codes ({@code SAIK}, {@code OHK}, …), which the schedule, box scores
 *       and standings share.</li>
 * </ul>
 */
public final class ShlMapper {

    /** The series code of the SHL itself in the season index, which also lists other series. */
    static final String SERIES_CODE = "SHL";
    static final String REGULAR_SEASON = "regular";

    private ShlMapper() {}

    /** One player's line from one game's box score, with what the player row needs. */
    public record PlayerLine(Long playerId, String firstName, String lastName, String positionCode,
                             String teamCode, PlayerGameLogDto gameLog) {}

    /**
     * Numeric game id for a game uuid.
     *
     * @param gameUuid ten lowercase alphanumerics, e.g. {@code "ks9ifw7p46"}
     * @return its base-36 value
     */
    public static long gameId(String gameUuid) {
        return Long.parseLong(gameUuid, 36);
    }

    /**
     * Plain season id for a season of the index, e.g. {@code "20262027"} for code {@code "2026"}.
     *
     * @param season season reference from the index
     * @return the season id, or null when the code is not a year
     */
    public static String seasonId(ShlLayoutInfoDto.Ref season) {
        if (season == null || season.getCode() == null || !season.getCode().matches("\\d{4}")) {
            return null;
        }
        int startYear = Integer.parseInt(season.getCode());
        return startYear + String.valueOf(startYear + 1);
    }

    /** Whether an index entry is an SHL regular season. */
    public static boolean isRegularSeason(ShlLayoutInfoDto.Ssgt ssgt) {
        return ssgt.getSeries() != null && SERIES_CODE.equals(ssgt.getSeries().getCode())
                && ssgt.getGameType() != null && REGULAR_SEASON.equals(ssgt.getGameType().getCode())
                && ssgt.getSeason() != null && ssgt.getSeason().getUuid() != null
                && ssgt.getSeries().getUuid() != null && ssgt.getGameType().getUuid() != null
                && seasonId(ssgt.getSeason()) != null;
    }

    /**
     * SHL regular seasons in the index, latest first.
     *
     * @param index every entry of the season index
     * @return the regular seasons, newest season first
     */
    public static List<ShlLayoutInfoDto.Ssgt> regularSeasonsLatestFirst(List<ShlLayoutInfoDto.Ssgt> index) {
        return index.stream()
                .filter(ShlMapper::isRegularSeason)
                .sorted(Comparator.comparing((ShlLayoutInfoDto.Ssgt ssgt) -> seasonId(ssgt.getSeason())).reversed())
                .toList();
    }

    /**
     * Game state in the NHL vocabulary the writers use. The schedule says {@code post-game}, the
     * game-info endpoint {@code post_game}; both mean final.
     */
    public static GameState gameState(String state) {
        if (state == null) {
            return GameState.UNKNOWN;
        }
        return switch (state.toLowerCase(Locale.ROOT).replace('_', '-')) {
            case "post-game", "finished", "final" -> GameState.FINAL;
            case "pre-game", "scheduled" -> GameState.FUT;
            case "live", "in-game", "intermission", "running" -> GameState.LIVE;
            default -> GameState.UNKNOWN;
        };
    }

    /**
     * A schedule game as a regular-season {@link GameDto}.
     *
     * @param game schedule entry
     * @return the game, or null when it lacks an id, a start time or a team
     */
    public static GameDto toGameDto(ShlScheduleDto.Game game) {
        if (game.getUuid() == null || !game.getUuid().matches("[a-z0-9]{1,12}")
                || game.getRawStartDateTime() == null
                || game.getHomeTeamInfo() == null || game.getHomeTeamInfo().getCode() == null
                || game.getAwayTeamInfo() == null || game.getAwayTeamInfo().getCode() == null) {
            return null;
        }
        GameDto dto = new GameDto();
        dto.setId(gameId(game.getUuid()));
        dto.setStartTimeUTC(game.getRawStartDateTime());
        // The local start is "yyyy-MM-dd HH:mm:ss"; afternoon games in Sweden share the UTC date anyway
        dto.setGameDate(game.getStartDateTime() != null && game.getStartDateTime().length() >= 10
                ? game.getStartDateTime().substring(0, 10)
                : game.getRawStartDateTime().substring(0, 10));
        dto.setGameType(BackfillRequest.REGULAR_SEASON_GAME_TYPE);
        dto.setGameState(gameState(game.getState()));
        dto.setHomeTeam(team(game.getHomeTeamInfo()));
        dto.setAwayTeam(team(game.getAwayTeamInfo()));
        GameDto.GameOutcome outcome = new GameDto.GameOutcome();
        outcome.setLastPeriodType(Boolean.TRUE.equals(game.getShootout()) ? "SO"
                : Boolean.TRUE.equals(game.getOvertime()) ? "OT" : "REG");
        dto.setGameOutcome(outcome);
        return dto;
    }

    private static GameDto.TeamInfo team(ShlScheduleDto.TeamInfo info) {
        GameDto.TeamInfo team = new GameDto.TeamInfo();
        team.setAbbrev(info.getCode());
        team.setScore(score(info.getScore()));
        return team;
    }

    /** A schedule score, or null for a game not started ({@code "N/A"}) or anything else unreadable. */
    static Integer score(String score) {
        if (score == null || !score.trim().matches("\\d{1,3}")) {
            return null;
        }
        return Integer.parseInt(score.trim());
    }

    /** Ids of completed games decided in overtime or a shootout. */
    public static Set<Long> overtimeGameIds(List<GameDto> games) {
        Set<Long> ids = new HashSet<>();
        for (GameDto game : games) {
            if (game.getGameState().isCompleted() && game.getGameOutcome() != null
                    && !"REG".equals(game.getGameOutcome().getLastPeriodType())) {
                ids.add(game.getId());
            }
        }
        return ids;
    }

    /**
     * The lines of every player who took part in a game. Skaters who were dressed but never got on
     * the ice ({@code TOI 00:00} and no points) and goalies who faced no shot are left out, so
     * games played match what the player actually played.
     *
     * @param boxScore the game's box score
     * @param game     the game, for date, teams and id
     * @return one line per player, home team first
     */
    public static List<PlayerLine> playerLines(ShlBoxScoreDto boxScore, GameDto game) {
        List<PlayerLine> lines = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        String home = game.getHomeTeam().getAbbrev();
        String away = game.getAwayTeam().getAbbrev();
        addSide(lines, seen, boxScore, game, true, home, away);
        addSide(lines, seen, boxScore, game, false, away, home);
        return lines;
    }

    private static void addSide(List<PlayerLine> lines, Set<Long> seen, ShlBoxScoreDto boxScore, GameDto game,
                                boolean homeSide, String teamCode, String opponent) {
        Map<String, ShlBoxScoreDto.Name> skaterNames = side(boxScore.getPlayers(), homeSide);
        Map<String, ShlBoxScoreDto.Name> goalieNames = side(boxScore.getGoalkeepers(), homeSide);

        List<ShlBoxScoreDto.SkaterLine> skaters = side(boxScore.getStats(), homeSide);
        for (ShlBoxScoreDto.SkaterLine skater : skaters != null ? skaters : List.<ShlBoxScoreDto.SkaterLine>of()) {
            Long playerId = skater.getInfo() != null ? skater.getInfo().getPlayerId() : null;
            int goals = orZero(skater.getGoals());
            int assists = orZero(skater.getAssists());
            if (playerId == null || (toiSeconds(skater.getTimeOnIce()) == 0 && goals + assists == 0)) {
                continue;
            }
            ShlBoxScoreDto.Name name = name(skaterNames, goalieNames, playerId);
            if (name == null || !seen.add(playerId)) {
                continue;
            }
            PlayerGameLogDto log = gameLog(game, teamCode, opponent, homeSide);
            log.setGoals(goals);
            log.setAssists(assists);
            log.setPoints(goals + assists);
            log.setPlusMinus(orZero(skater.getPlusMinus()));
            log.setShots(orZero(skater.getShots()));
            log.setToi(formatToi(toiSeconds(skater.getTimeOnIce())));
            lines.add(new PlayerLine(playerId, name.getFirstName(), name.getLastName(),
                    positionCode(skater.getPosition()), teamCode, log));
        }

        List<ShlBoxScoreDto.GoalieLine> goalies = side(boxScore.getGkStats(), homeSide);
        for (ShlBoxScoreDto.GoalieLine goalie : goalies != null ? goalies : List.<ShlBoxScoreDto.GoalieLine>of()) {
            Long playerId = goalie.getInfo() != null ? goalie.getInfo().getPlayerId() : null;
            boolean played = orZero(goalie.getGoalsAgainst()) > 0 || orZero(goalie.getShotsAgainst()) > 0
                    || orZero(goalie.getSaves()) > 0;
            if (playerId == null || !played) {
                continue;
            }
            ShlBoxScoreDto.Name name = name(goalieNames, skaterNames, playerId);
            if (name == null || !seen.add(playerId)) {
                continue;
            }
            // Goalie lines carry no scoring; their rare points are not in the box score
            PlayerGameLogDto log = gameLog(game, teamCode, opponent, homeSide);
            log.setGoals(0);
            log.setAssists(0);
            log.setPoints(0);
            log.setPlusMinus(0);
            log.setShots(0);
            lines.add(new PlayerLine(playerId, name.getFirstName(), name.getLastName(), "G", teamCode, log));
        }
    }

    private static PlayerGameLogDto gameLog(GameDto game, String teamCode, String opponent, boolean homeSide) {
        PlayerGameLogDto log = new PlayerGameLogDto();
        log.setGameId(game.getId());
        log.setGameDate(game.getGameDate());
        log.setOpponentAbbrev(opponent);
        log.setHomeRoadFlag(homeSide ? "H" : "R");
        return log;
    }

    private static <T> T side(ShlBoxScoreDto.Sides<T> sides, boolean home) {
        if (sides == null) {
            return null;
        }
        return home ? sides.getHomeTeamValue() : sides.getAwayTeamValue();
    }

    private static ShlBoxScoreDto.Name name(Map<String, ShlBoxScoreDto.Name> primary,
                                            Map<String, ShlBoxScoreDto.Name> fallback, Long playerId) {
        String key = String.valueOf(playerId);
        ShlBoxScoreDto.Name name = primary != null ? primary.get(key) : null;
        if (name == null && fallback != null) {
            name = fallback.get(key);
        }
        if (name == null || name.getFirstName() == null || name.getLastName() == null) {
            return null;
        }
        return name;
    }

    /** SHL positions in the NHL codes the site uses: C, L, R, D, G. */
    static String positionCode(String position) {
        if (position == null) {
            return null;
        }
        return switch (position.toUpperCase(Locale.ROOT)) {
            case "CE", "C" -> "C";
            case "LW", "L" -> "L";
            case "RW", "R" -> "R";
            case "LD", "RD", "D" -> "D";
            case "GK", "G" -> "G";
            default -> position;
        };
    }

    /** A stored game log back in the shape the writers take, to merge it with new lines. */
    public static PlayerGameLogDto fromStored(GameLog stored) {
        PlayerGameLogDto log = new PlayerGameLogDto();
        log.setGameId(stored.getGameId());
        log.setGameDate(stored.getGameDate().toString());
        log.setOpponentAbbrev(stored.getOpponentTeamCode());
        log.setHomeRoadFlag(Boolean.TRUE.equals(stored.getHomeGame()) ? "H" : "R");
        log.setGoals(stored.getGoals());
        log.setAssists(stored.getAssists());
        log.setPoints(stored.getPoints());
        log.setPlusMinus(stored.getPlusMinus());
        log.setShots(stored.getShots());
        log.setToi(formatToi(stored.getTimeOnIce() != null ? stored.getTimeOnIce() : 0));
        return log;
    }

    /** Orders game logs most recent first, as the statistics and writers expect. */
    public static List<PlayerGameLogDto> mostRecentFirst(Iterable<PlayerGameLogDto> logs) {
        List<PlayerGameLogDto> ordered = new ArrayList<>();
        logs.forEach(ordered::add);
        ordered.sort(Comparator.comparing(PlayerGameLogDto::getGameDate)
                .thenComparing(PlayerGameLogDto::getGameId).reversed());
        return ordered;
    }

    /**
     * A team row from the league table and the team's completed games.
     *
     * @param row           standings row
     * @param seasonKey     storage key of the season
     * @param chronological the team's completed games, oldest first
     * @param overtimeGames ids of games decided in overtime or a shootout
     * @return the team, ready to save
     */
    public static Team toTeam(ShlStandingsDto.Row row, String seasonKey, List<TeamGame> chronological,
                              Set<Long> overtimeGames) {
        Team team = new Team();
        team.setTeamCode(row.getId());
        team.setSeasonId(seasonKey);
        ShlStandingsDto.TeamInfo info = row.getInfo() != null ? row.getInfo().getTeamInfo() : null;
        String name = info != null && info.getTeamNames() != null ? info.getTeamNames().getLongName() : null;
        team.setTeamName(name != null && !name.isBlank() ? name.trim() : row.getId());
        team.setLogoUrl(info != null ? info.getTeamMedia() : null);
        int gamesPlayed = orZero(row.getGamesPlayed());
        int points = orZero(row.getPoints());
        team.setGamesPlayed(gamesPlayed);
        team.setWins(orZero(row.getRegulationWins()) + orZero(row.getOvertimeWins()));
        team.setLosses(orZero(row.getLosses()));
        team.setOvertimeLosses(orZero(row.getOvertimeLosses()));
        team.setPoints(points);
        team.setLeagueSequence(row.getRank());
        team.setPointPercentage(gamesPlayed > 0 ? (double) points / (League.SHL.pointsForWin() * gamesPlayed) : 0.0);
        team.setGoalsFor(orZero(row.getGoalsFor()));
        team.setGoalsAgainst(orZero(row.getGoalsAgainst()));
        applyForm(team, chronological, overtimeGames);
        team.setLastUpdated(LocalDateTime.now());
        return team;
    }

    /**
     * Sets last-10 form and the current win or loss streak from completed games, with SHL points:
     * 3 for a regulation win, 2 for an overtime or shootout win, 1 for an overtime or shootout
     * loss. Any loss continues a losing streak, as in the NHL view.
     */
    static void applyForm(Team team, List<TeamGame> chronological, Set<Long> overtimeGames) {
        int n = Math.min(10, chronological.size());
        if (n > 0) {
            int points = 0;
            for (TeamGame game : chronological.subList(chronological.size() - n, chronological.size())) {
                points += gamePoints(game, overtimeGames);
            }
            team.setLast10GamesPointPercentage((double) points / (League.SHL.pointsForWin() * n));
            team.setLast10GamesPPG((double) points / n);
        }
        int winStreak = 0;
        int lossStreak = 0;
        for (int i = chronological.size() - 1; i >= 0; i--) {
            boolean won = Boolean.TRUE.equals(chronological.get(i).getWon());
            if (won && lossStreak == 0) {
                winStreak++;
            } else if (!won && winStreak == 0) {
                lossStreak++;
            } else {
                break;
            }
        }
        team.setCurrentWinStreak(winStreak);
        team.setCurrentLossStreak(lossStreak);
    }

    static int gamePoints(TeamGame game, Set<Long> overtimeGames) {
        if (Boolean.TRUE.equals(game.getWon())) {
            return overtimeGames.contains(game.getGameId()) ? 2 : 3;
        }
        return Boolean.TRUE.equals(game.getOvertimeLoss()) ? 1 : 0;
    }

    /** Parses {@code "mm:ss"} into seconds; anything unreadable counts as zero. */
    static int toiSeconds(String toi) {
        if (toi == null || toi.isBlank()) {
            return 0;
        }
        String[] parts = toi.trim().split(":");
        try {
            return Integer.parseInt(parts[0]) * 60 + (parts.length > 1 ? Integer.parseInt(parts[1]) : 0);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String formatToi(int seconds) {
        return "%d:%02d".formatted(seconds / 60, seconds % 60);
    }

    private static int orZero(Integer value) {
        return value != null ? value : 0;
    }
}
