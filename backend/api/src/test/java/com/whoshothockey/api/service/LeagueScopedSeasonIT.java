package com.whoshothockey.api.service;

import com.whoshothockey.api.dto.PlayerStandingsDto;
import com.whoshothockey.api.dto.TeamGameLogDto;
import com.whoshothockey.api.dto.TeamStandingsDto;
import com.whoshothockey.domain.League;
import com.whoshothockey.domain.entity.CurrentSeason;
import com.whoshothockey.domain.entity.Player;
import com.whoshothockey.domain.entity.Team;
import com.whoshothockey.domain.entity.TeamGame;
import com.whoshothockey.domain.repository.CurrentSeasonRepository;
import com.whoshothockey.domain.repository.PlayerRepository;
import com.whoshothockey.domain.repository.TeamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/**
 * NHL and SHL rows share the tables, told apart by the season key: each league's requests see only
 * that league's season, even when the plain season id and player ids are the same. Each test rolls
 * back.
 */
@Tag("integration")
@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({PlayerService.class, TeamService.class, SearchService.class, SeasonResolver.class})
class LeagueScopedSeasonIT {

    private static final String SEASON = "20262027";
    private static final long SHARED_ID = 1437L;

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(DockerImageName.parse("postgres:16"));

    @Autowired
    private PlayerService playerService;
    @Autowired
    private TeamService teamService;
    @Autowired
    private SearchService searchService;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private TeamRepository teamRepository;
    @Autowired
    private CurrentSeasonRepository currentSeasonRepository;
    @Autowired
    private TestEntityManager entityManager;

    @BeforeEach
    void seed() {
        activate(League.NHL, SEASON);
        activate(League.SHL, League.SHL.seasonKey(SEASON));
        saveTeam("TOR", SEASON, 40);
        saveTeam("FBK", "SHL-" + SEASON, 58);
        savePlayer(SHARED_ID, SEASON, "Nhl", "TOR");
        savePlayer(SHARED_ID, "SHL-" + SEASON, "Shl", "FBK");
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void eachLeagueResolvesItsOwnActiveSeason() {
        assertThat(playerService.getPlayerStandings(League.SHL, null))
                .extracting(PlayerStandingsDto::lastName).containsExactly("Shl");
        assertThat(playerService.getPlayerStandings(null))
                .extracting(PlayerStandingsDto::lastName).containsExactly("Nhl");
        assertThat(teamService.getTeamStandings(League.SHL, null))
                .extracting(TeamStandingsDto::teamCode).containsExactly("FBK");
        assertThat(teamService.getTeamStandings(League.NHL, SEASON))
                .extracting(TeamStandingsDto::teamCode).containsExactly("TOR");
    }

    @Test
    void sameIdIsADifferentPlayerInEachLeague() {
        assertThat(playerService.getPlayerDetail(League.SHL, SHARED_ID, SEASON).lastName()).isEqualTo("Shl");
        assertThat(playerService.getPlayerDetail(League.NHL, SHARED_ID, SEASON).lastName()).isEqualTo("Nhl");
    }

    @Test
    void shlSeasonsAreFiftyTwoGamesLong() {
        assertThat(playerService.getPlayerDetail(League.SHL, SHARED_ID, null).seasonGames()).isEqualTo(52);
        assertThat(playerService.getPlayerDetail(League.NHL, SHARED_ID, null).seasonGames()).isEqualTo(84);
    }

    @Test
    void searchIndexCarriesThePlainSeasonId() {
        var index = searchService.getSearchIndex(League.SHL, null);
        assertThat(index.season()).isEqualTo(SEASON);
        assertThat(index.count()).isEqualTo(2);
    }

    @Test
    void teamGameLogCarriesLeagueStandingsPoints() {
        saveTeamGame(1L, "FBK", "SHL-" + SEASON, true, false, false);
        saveTeamGame(2L, "FBK", "SHL-" + SEASON, true, true, false);
        saveTeamGame(3L, "FBK", "SHL-" + SEASON, false, true, true);
        saveTeamGame(4L, "TOR", SEASON, true, false, false);
        entityManager.flush();

        assertThat(teamService.getTeamGameLog(League.SHL, "FBK", null))
                .extracting(TeamGameLogDto::gameId, TeamGameLogDto::points)
                .containsExactlyInAnyOrder(
                        tuple(1L, 3),
                        tuple(2L, 2),
                        tuple(3L, 1));
        assertThat(teamService.getTeamGameLog(League.NHL, "TOR", null))
                .extracting(TeamGameLogDto::points).containsExactly(2);
    }

    private void saveTeamGame(long gameId, String team, String season, boolean won, boolean overtime,
                              boolean overtimeLoss) {
        TeamGame game = new TeamGame();
        game.setGameId(gameId);
        game.setTeamCode(team);
        game.setSeasonId(season);
        game.setGameDate(LocalDate.of(2026, 10, 1).plusDays(gameId));
        game.setWon(won);
        game.setOvertime(overtime);
        game.setOvertimeLoss(overtimeLoss);
        game.setGameType("2");
        entityManager.persist(game);
    }

    private void activate(League league, String seasonKey) {
        CurrentSeason season = new CurrentSeason();
        season.setSeasonId(seasonKey);
        season.setLeague(league.name());
        season.setIsActive(true);
        season.setLastUpdated(LocalDateTime.now());
        currentSeasonRepository.save(season);
    }

    private void saveTeam(String code, String season, int points) {
        Team team = new Team();
        team.setTeamCode(code);
        team.setSeasonId(season);
        team.setTeamName(code);
        team.setPoints(points);
        team.setGamesPlayed(24);
        teamRepository.save(team);
    }

    private void savePlayer(long id, String season, String lastName, String teamCode) {
        playerRepository.save(Player.builder()
                .id(new Player.PlayerId(id, season))
                .firstName("Test").lastName(lastName)
                .teamCode(teamCode)
                .gamesPlayed(10).points(5).goals(2).assists(3)
                .build());
    }
}
