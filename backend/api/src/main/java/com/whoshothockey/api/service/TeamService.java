package com.whoshothockey.api.service;

import com.whoshothockey.api.config.GlobalExceptionHandler;
import com.whoshothockey.api.dto.RosterPlayerDto;
import com.whoshothockey.api.dto.TeamDetailDto;
import com.whoshothockey.api.dto.TeamGameLogDto;
import com.whoshothockey.api.dto.TeamNextGameDto;
import com.whoshothockey.api.dto.TeamStandingsDto;
import com.whoshothockey.domain.League;
import com.whoshothockey.domain.entity.Player;
import com.whoshothockey.domain.entity.Team;
import com.whoshothockey.domain.entity.TeamGame;
import com.whoshothockey.domain.entity.TeamNextGame;
import com.whoshothockey.domain.repository.PlayerRepository;
import com.whoshothockey.domain.repository.TeamGameRepository;
import com.whoshothockey.domain.repository.TeamNextGameRepository;
import com.whoshothockey.domain.repository.TeamRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;

/**
 * Service providing team statistics and standings for the API layer.
 */
@Service
@RequiredArgsConstructor
public class TeamService {

    private final TeamRepository teamRepository;
    private final SeasonResolver seasonResolver;
    private final TeamGameRepository teamGameRepository;
    private final PlayerRepository playerRepository;
    private final TeamNextGameRepository teamNextGameRepository;

    /**
     * Get all teams for a season ordered by points descending.
     *
     * @param season season identifier, or null to auto-detect active season
     * @return team standings sorted by points
     */
    public List<TeamStandingsDto> getTeamStandings(String season) {
        return getTeamStandings(League.NHL, season);
    }

    public List<TeamStandingsDto> getTeamStandings(League league, String season) {
        String resolved = seasonResolver.resolve(league, season);
        int seasonGames = SeasonPace.regularSeasonGames(resolved);
        return teamRepository.findBySeasonIdOrderByPointsDesc(resolved).stream()
                .map(team -> toStandingsDto(team, seasonGames))
                .toList();
    }

    /**
     * Get teams currently on a win streak for a season.
     *
     * @param season season identifier, or null to auto-detect active season
     * @return teams with active win streaks
     */
    public List<TeamStandingsDto> getTeamWinStreaks(String season) {
        return getTeamWinStreaks(League.NHL, season);
    }

    public List<TeamStandingsDto> getTeamWinStreaks(League league, String season) {
        String resolved = seasonResolver.resolve(league, season);
        int seasonGames = SeasonPace.regularSeasonGames(resolved);
        return teamRepository.findTeamsWithWinStreaks(resolved).stream()
                .map(team -> toStandingsDto(team, seasonGames))
                .toList();
    }

    /**
     * Get teams currently on a loss streak for a season.
     *
     * @param season season identifier, or null to auto-detect active season
     * @return teams with active loss streaks
     */
    public List<TeamStandingsDto> getTeamLossStreaks(String season) {
        return getTeamLossStreaks(League.NHL, season);
    }

    public List<TeamStandingsDto> getTeamLossStreaks(League league, String season) {
        String resolved = seasonResolver.resolve(league, season);
        int seasonGames = SeasonPace.regularSeasonGames(resolved);
        return teamRepository.findTeamsWithLossStreaks(resolved).stream()
                .map(team -> toStandingsDto(team, seasonGames))
                .toList();
    }

    /**
     * Get detailed team information including roster.
     *
     * @param teamCode team abbreviation code
     * @param season season identifier, or null to auto-detect active season
     * @return team detail with roster
     * @throws GlobalExceptionHandler.TeamNotFoundException if team not found
     */
    public TeamDetailDto getTeamDetail(String teamCode, String season) {
        return getTeamDetail(League.NHL, teamCode, season);
    }

    public TeamDetailDto getTeamDetail(League league, String teamCode, String season) {
        String resolved = seasonResolver.resolve(league, season);
        Team team = teamRepository.findByTeamCodeAndSeasonId(teamCode, resolved)
                .orElseThrow(() -> new GlobalExceptionHandler.TeamNotFoundException(teamCode));

        // The official roster; seasons stored without one (backfilled) list the team's players.
        List<Player> players = playerRepository.findRosterPlayers(teamCode, resolved);
        if (players.isEmpty()) {
            players = playerRepository.findByTeamCodeAndIdSeasonId(teamCode, resolved);
        }
        List<RosterPlayerDto> roster = players.stream()
                .map(this::toRosterPlayerDto)
                .toList();

        return toDetailDto(team, roster, SeasonPace.regularSeasonGames(resolved));
    }

    /**
     * Get the game log for a team in a season.
     *
     * @param teamCode team abbreviation code
     * @param season season identifier, or null to auto-detect active season
     * @return game log entries ordered by game date descending
     */
    public List<TeamGameLogDto> getTeamGameLog(String teamCode, String season) {
        return getTeamGameLog(League.NHL, teamCode, season);
    }

    public List<TeamGameLogDto> getTeamGameLog(League league, String teamCode, String season) {
        String resolved = seasonResolver.resolve(league, season);
        return teamGameRepository.findByTeamCodeAndSeasonIdOrderByGameDateDesc(teamCode, resolved).stream()
                .map(this::toGameLogDto)
                .toList();
    }

    /**
     * Get every team's next unfinished game for a season.
     *
     * @param season season identifier, or null to auto-detect active season
     * @return next games ordered by team code; teams without one are left out
     */
    public List<TeamNextGameDto> getNextGames(String season) {
        return getNextGames(League.NHL, season);
    }

    public List<TeamNextGameDto> getNextGames(League league, String season) {
        String resolved = seasonResolver.resolve(league, season);
        return teamNextGameRepository.findBySeasonId(resolved).stream()
                .sorted(Comparator.comparing(TeamNextGame::getTeamCode))
                .map(this::toNextGameDto)
                .toList();
    }

    private TeamNextGameDto toNextGameDto(TeamNextGame game) {
        return new TeamNextGameDto(
                game.getTeamCode(),
                game.getOpponentTeamCode(),
                Boolean.TRUE.equals(game.getHomeGame()),
                game.getGameDate(),
                game.getStartTimeUtc(),
                game.getGameState()
        );
    }

    private TeamStandingsDto toStandingsDto(Team team, int seasonGames) {
        return new TeamStandingsDto(
                team.getTeamCode(),
                team.getTeamName(),
                team.getLogoUrl(),
                team.getGamesPlayed(),
                team.getWins(),
                team.getLosses(),
                team.getOvertimeLosses(),
                team.getPoints(),
                team.getPointPercentage(),
                team.getGoalsFor(),
                team.getGoalsAgainst(),
                team.getGoalDifferential(),
                team.getConferenceName(),
                team.getDivisionName(),
                team.getCurrentWinStreak(),
                team.getCurrentLossStreak(),
                team.getLast10GamesPointPercentage(),
                team.getLast10GamesPPG(),
                team.getGamesPlayed() == null ? null : SeasonPace.projectedPointsAtRate(
                        team.getPoints(), team.getLast10GamesPPG(), seasonGames - team.getGamesPlayed())
        );
    }

    private TeamDetailDto toDetailDto(Team team, List<RosterPlayerDto> roster, int seasonGames) {
        return new TeamDetailDto(
                team.getTeamCode(),
                team.getTeamName(),
                team.getLogoUrl(),
                team.getGamesPlayed(),
                team.getWins(),
                team.getLosses(),
                team.getOvertimeLosses(),
                team.getPoints(),
                team.getPointPercentage(),
                team.getGoalsFor(),
                team.getGoalsAgainst(),
                team.getGoalDifferential(),
                team.getConferenceName(),
                team.getDivisionName(),
                team.getCurrentWinStreak(),
                team.getCurrentLossStreak(),
                team.getLast10GamesPointPercentage(),
                team.getLast10GamesPPG(),
                seasonGames,
                SeasonPace.projectedPoints(team.getPoints(), team.getGamesPlayed(), seasonGames),
                roster
        );
    }

    private RosterPlayerDto toRosterPlayerDto(Player player) {
        return new RosterPlayerDto(
                player.getId().playerId(),
                player.getFullName(),
                player.getPositionCode(),
                player.getTeamCode(),
                player.getGoals(),
                player.getAssists(),
                player.getPoints()
        );
    }

    private TeamGameLogDto toGameLogDto(TeamGame game) {
        return new TeamGameLogDto(
                game.getGameId(),
                game.getGameDate(),
                game.getOpponentTeamCode(),
                game.getHomeGame(),
                game.getGoalsFor(),
                game.getGoalsAgainst(),
                game.getWon(),
                game.getOvertimeLoss(),
                game.getGameType(),
                game.getGameNumber(),
                League.of(game.getSeasonId()).gamePoints(Boolean.TRUE.equals(game.getWon()),
                        Boolean.TRUE.equals(game.getOvertime()), Boolean.TRUE.equals(game.getOvertimeLoss()))
        );
    }
}
