package com.whoshothockey.datajob.backfill;

import com.whoshothockey.datajob.model.BackfillRequest;
import com.whoshothockey.datajob.model.BackfillSummary;
import com.whoshothockey.datajob.service.NhlApiService;
import com.whoshothockey.datajob.service.SeasonBackfillService;
import com.whoshothockey.domain.entity.CurrentSeason;
import com.whoshothockey.domain.entity.Player;
import com.whoshothockey.domain.entity.Team;
import com.whoshothockey.domain.repository.CurrentSeasonRepository;
import com.whoshothockey.domain.repository.PlayerRepository;
import com.whoshothockey.domain.repository.TeamRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;

import static com.whoshothockey.datajob.backfill.BackfillFixtures.PLAYER_ID;
import static com.whoshothockey.datajob.backfill.BackfillFixtures.SEASON_ID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Integration coverage for FR-004 (other seasons untouched), FR-005 (active-season marker
 * untouched), and SC-006 (current-season data provably unaffected by a backfill).
 */
class BackfillSeasonIsolationIT extends PostgresIntegrationTestBase {

    @MockitoBean
    private NhlApiService nhlApiService;

    @Autowired
    private SeasonBackfillService seasonBackfillService;
    @Autowired
    private PlayerRepository playerRepository;
    @Autowired
    private TeamRepository teamRepository;
    @Autowired
    private CurrentSeasonRepository currentSeasonRepository;

    private static final String CURRENT_SEASON_ID = "20242025";

    @Test
    void backfillOfPastSeason_leavesCurrentSeasonAndActiveMarkerUntouched() {
        // Seed pre-existing current-season data and the active-season marker.
        Player currentSeasonPlayer = Player.builder()
                .id(new Player.PlayerId(PLAYER_ID, CURRENT_SEASON_ID))
                .firstName("Connor").lastName("McDavid")
                .gamesPlayed(10).points(20).goals(10).assists(10)
                .build();
        playerRepository.save(currentSeasonPlayer);

        CurrentSeason activeSeason = new CurrentSeason();
        activeSeason.setSeasonId(CURRENT_SEASON_ID);
        activeSeason.setSeasonDisplayName("2024-2025");
        activeSeason.setIsActive(true);
        activeSeason.setLastUpdated(LocalDateTime.parse("2025-01-01T00:00:00"));
        currentSeasonRepository.save(activeSeason);

        long playersBefore = playerRepository.count();
        long teamsBefore = teamRepository.count();
        CurrentSeason activeBefore = currentSeasonRepository.findByLeagueAndIsActiveTrue("NHL").orElseThrow();

        BackfillTestSupport.stubUpstream(nhlApiService);

        BackfillRequest request = BackfillRequest.validate(SEASON_ID, List.of(
                BackfillFixtures.season(SEASON_ID,
                        LocalDateTime.of(2023, 10, 1, 0, 0), LocalDateTime.of(2024, 4, 17, 0, 0))));

        BackfillSummary summary = seasonBackfillService.run(request, false);

        assertTrue(summary.success());
        // Current-season row count is unchanged: only the backfilled season's rows were added.
        assertEquals(playersBefore + 1, playerRepository.count(), "exactly one new player row (the backfilled one) should exist");
        assertTrue(teamRepository.count() > teamsBefore, "backfilled teams should be added");

        // The pre-existing current-season player is untouched.
        Player stillThere = playerRepository.findById(new Player.PlayerId(PLAYER_ID, CURRENT_SEASON_ID)).orElseThrow();
        assertEquals(20, stillThere.getPoints());

        // The active-season marker was not moved.
        CurrentSeason activeAfter = currentSeasonRepository.findByLeagueAndIsActiveTrue("NHL").orElseThrow();
        assertEquals(activeBefore.getSeasonId(), activeAfter.getSeasonId());
        assertEquals(CURRENT_SEASON_ID, activeAfter.getSeasonId());
        assertEquals(1, currentSeasonRepository.findAllByLeagueAndIsActiveTrue("NHL").size(),
                "backfilling must not create a second active row");
    }
}
