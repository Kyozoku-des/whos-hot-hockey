package com.whoshothockey.datajob.backfill;

import com.whoshothockey.datajob.exception.ApiClientException;
import com.whoshothockey.datajob.service.shl.ShlApiService;
import com.whoshothockey.datajob.service.shl.ShlFixtures;
import com.whoshothockey.datajob.service.shl.ShlMapper;
import com.whoshothockey.datajob.service.shl.ShlSyncService;
import com.whoshothockey.domain.entity.CurrentSeason;
import com.whoshothockey.domain.entity.GameLog;
import com.whoshothockey.domain.entity.Player;
import com.whoshothockey.domain.entity.Team;
import com.whoshothockey.domain.entity.TeamNextGame;
import com.whoshothockey.domain.repository.CurrentSeasonRepository;
import com.whoshothockey.domain.repository.GameLogRepository;
import com.whoshothockey.domain.repository.PlayerRepository;
import com.whoshothockey.domain.repository.SyncStatusRepository;
import com.whoshothockey.domain.repository.TeamGameRepository;
import com.whoshothockey.domain.repository.TeamNextGameRepository;
import com.whoshothockey.domain.repository.TeamRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The SHL sync against Postgres, with the shl.se API replaced by the fixture season: what lands in
 * the shared tables under the SHL season key, that the NHL season is left alone, and which box
 * scores later syncs fetch again.
 */
class ShlSyncIT extends PostgresIntegrationTestBase {

    private static final String KEY = ShlFixtures.SEASON_KEY;

    @MockitoBean
    private ShlApiService shlApiService;

    @Autowired
    private ShlSyncService shlSyncService;
    @Autowired
    private CurrentSeasonRepository currentSeasonRepository;
    @Autowired
    private TeamRepository teamRepository;
    @Autowired
    private TeamGameRepository teamGameRepository;
    @Autowired
    private TeamNextGameRepository teamNextGameRepository;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private GameLogRepository gameLogRepository;
    @Autowired
    private SyncStatusRepository syncStatusRepository;

    @BeforeEach
    void stubShl() {
        when(shlApiService.getSeasons()).thenReturn(ShlFixtures.seasons());
        when(shlApiService.getSchedule(any())).thenReturn(ShlFixtures.schedule());
        when(shlApiService.getStandings(anyString())).thenReturn(ShlFixtures.standings());
        when(shlApiService.getBoxScore(anyString()))
                .thenAnswer(invocation -> ShlFixtures.boxScore(invocation.getArgument(0)));
    }

    @Test
    void syncWritesTheSeasonUnderItsShlKeyAndLeavesTheNhlSeasonActive() {
        CurrentSeason nhl = new CurrentSeason();
        nhl.setSeasonId("20262027");
        nhl.setSeasonDisplayName("2026-2027");
        nhl.setIsActive(true);
        nhl.setLastUpdated(LocalDateTime.now());
        currentSeasonRepository.save(nhl);

        var outcome = shlSyncService.syncCurrentSeason(false).orElseThrow();

        assertEquals(new ShlSyncService.SyncOutcome(KEY, 3, 3, 0, 9, 0), outcome);
        assertEquals("20262027", currentSeasonRepository.findByLeagueAndIsActiveTrue("NHL").orElseThrow().getSeasonId());
        CurrentSeason shl = currentSeasonRepository.findByLeagueAndIsActiveTrue("SHL").orElseThrow();
        assertEquals(KEY, shl.getSeasonId());
        assertEquals("2026-2027", shl.getSeasonDisplayName());
        assertTrue(syncStatusRepository.findById("stats-shl").isPresent());

        // Teams, in table order, with SHL points
        List<Team> teams = teamRepository.findBySeasonIdOrderByPointsDesc(KEY);
        assertEquals(List.of("BIF", "SAIK", "FBK"), teams.stream().map(Team::getTeamCode).toList());
        Team brynas = teams.getFirst();
        assertEquals(4, brynas.getPoints());
        assertEquals(4.0 / 6, brynas.getPointPercentage(), 1e-9);
        // Regulation win (3) then shootout loss (1)
        assertEquals(2.0, brynas.getLast10GamesPPG(), 1e-9);
        assertEquals(1, brynas.getCurrentLossStreak());
        assertTrue(teamRepository.findBySeasonIdOrderByPointsDesc("20262027").isEmpty());

        assertEquals(6, teamGameRepository.findBySeasonId(KEY).size());
        TeamNextGame next = teamNextGameRepository.findById(new TeamNextGame.TeamNextGameKey("BIF", KEY)).orElseThrow();
        assertEquals(ShlMapper.gameId("testgame04"), next.getGameId());
        assertEquals("SAIK", next.getOpponentTeamCode());

        // Players: everyone who played, not the dressed skater (103) or backup goalie (902)
        Map<Long, Player> players = playerRepository.findByIdSeasonIdOrderByPointsDesc(KEY).stream()
                .collect(Collectors.toMap(player -> player.getId().playerId(), Function.identity()));
        assertEquals(java.util.Set.of(101L, 102L, 201L, 202L, 301L, 302L, 901L, 903L, 904L), players.keySet());
        Player ek = players.get(101L);
        assertEquals("Anton Ek", ek.getFullName());
        assertEquals("BIF", ek.getTeamCode());
        assertEquals("C", ek.getPositionCode());
        assertEquals(2, ek.getGamesPlayed());
        assertEquals(3, ek.getPoints());
        assertEquals(0, ek.getCurrentPointStreak());
        assertEquals(1, ek.getCurrentPointlessStreak());
        assertEquals(1.5, ek.getPointsPerLastNGames(), 1e-9);
        Player sjo = players.get(201L);
        assertEquals(2, sjo.getCurrentPointStreak());
        assertEquals(3, sjo.getGoals());

        List<GameLog> ekGames = gameLogRepository.findByPlayerIdAndSeasonIdOrderByGameNumberAsc(101L, KEY);
        assertEquals(List.of(1, 2), ekGames.stream().map(GameLog::getGameNumber).toList());
        assertEquals(List.of(true, false), ekGames.stream().map(GameLog::getGameWon).toList());
        assertEquals(1092, ekGames.getFirst().getTimeOnIce());
    }

    @Test
    void incrementalSyncsFetchOnlyNewGamesAndFullSyncsFetchAll() {
        shlSyncService.syncCurrentSeason(false);
        var second = shlSyncService.syncCurrentSeason(false).orElseThrow();
        assertEquals(0, second.boxScores());
        verify(shlApiService, times(1)).getBoxScore("testgame01");

        var full = shlSyncService.syncCurrentSeason(true).orElseThrow();
        assertEquals(3, full.boxScores());
        verify(shlApiService, times(2)).getBoxScore("testgame01");
        assertEquals(2, playerRepository.findById(new Player.PlayerId(101L, KEY)).orElseThrow().getGamesPlayed());
        assertEquals(2, gameLogRepository.findByPlayerIdAndSeasonId(101L, KEY).size(),
                "a full sync rewrites game logs in place");
    }

    @Test
    void failedBoxScoreIsFetchedAgainBySecondSync() {
        when(shlApiService.getBoxScore("testgame02")).thenThrow(new ApiClientException("HTTP 503"));

        var first = shlSyncService.syncCurrentSeason(false).orElseThrow();
        assertEquals(1, first.failedGames());
        assertFalse(first.complete());
        assertEquals(1, playerRepository.findById(new Player.PlayerId(201L, KEY)).orElseThrow().getPoints());

        doReturn(ShlFixtures.boxScore("testgame02")).when(shlApiService).getBoxScore("testgame02");
        var second = shlSyncService.syncCurrentSeason(false).orElseThrow();

        assertEquals(1, second.boxScores());
        verify(shlApiService, times(1)).getBoxScore("testgame01");
        Player sjo = playerRepository.findById(new Player.PlayerId(201L, KEY)).orElseThrow();
        assertEquals(2, sjo.getGamesPlayed());
        assertEquals(3, sjo.getGoals());
    }

    @Test
    void backfillLoadsAPastSeasonWithoutActivatingIt() {
        var outcome = shlSyncService.backfillSeason("20252026").orElseThrow();

        assertEquals("SHL-20252026", outcome.seasonKey());
        assertTrue(currentSeasonRepository.findByLeagueAndIsActiveTrue("SHL").isEmpty());
        assertEquals(3, teamRepository.findBySeasonIdOrderByPointsDesc("SHL-20252026").size());
    }
}
