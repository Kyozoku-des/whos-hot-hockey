package com.whoshothockey.datajob.config;

import com.whoshothockey.datajob.dto.shl.ShlLayoutInfoDto;
import com.whoshothockey.datajob.exception.ApiClientException;
import com.whoshothockey.datajob.service.NhlApiService;
import com.whoshothockey.datajob.service.SeasonBackfillService;
import com.whoshothockey.datajob.service.shl.ShlSyncService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** Exit codes of an SHL backfill ({@code --backfill.league=shl}). */
@ExtendWith(MockitoExtension.class)
class ShlBackfillRunnerTest {

    private static final String SEASON = "20242025";

    @Mock
    private NhlApiService nhlApiService;
    @Mock
    private SeasonBackfillService seasonBackfillService;
    @Mock
    private ShlSyncService shlSyncService;
    @Mock
    private ConfigurableApplicationContext context;

    private final ShlLayoutInfoDto.Ssgt ssgt = new ShlLayoutInfoDto.Ssgt();

    @Test
    void completeBackfill_exits0_withoutTouchingTheNhl() {
        when(shlSyncService.findSeason(SEASON)).thenReturn(ssgt);
        when(shlSyncService.backfillSeason(ssgt)).thenReturn(Optional.of(outcome(0)));

        assertEquals(0, runner("shl", false).execute());
        verifyNoInteractions(nhlApiService, seasonBackfillService);
    }

    @Test
    void seasonBeforeBoxScores_exits1() {
        when(shlSyncService.findSeason(SEASON)).thenThrow(new IllegalArgumentException("SHL box scores start with 20232024"));

        assertEquals(1, runner("SHL", false).execute());
        verify(shlSyncService, never()).backfillSeason(ssgt);
    }

    @Test
    void unknownLeague_exits1() {
        assertEquals(1, runner("khl", false).execute());
        verifyNoInteractions(shlSyncService, nhlApiService);
    }

    @Test
    void seasonIndexUnavailable_exits2() {
        when(shlSyncService.findSeason(SEASON)).thenThrow(new ApiClientException("HTTP 503"));

        assertEquals(2, runner("shl", false).execute());
    }

    @Test
    void pendingBoxScores_exit2() {
        when(shlSyncService.findSeason(SEASON)).thenReturn(ssgt);
        when(shlSyncService.backfillSeason(ssgt)).thenReturn(Optional.of(outcome(1)));

        assertEquals(2, runner("shl", false).execute());
    }

    @Test
    void seasonBeingWritten_exits3() {
        when(shlSyncService.findSeason(SEASON)).thenReturn(ssgt);
        when(shlSyncService.backfillSeason(ssgt)).thenReturn(Optional.empty());

        assertEquals(3, runner("shl", false).execute());
    }

    @Test
    void dryRun_validatesWithoutWriting() {
        when(shlSyncService.findSeason(SEASON)).thenReturn(ssgt);

        assertEquals(0, runner("shl", true).execute());
        verify(shlSyncService, never()).backfillSeason(ssgt);
    }

    private BackfillRunner runner(String league, boolean dryRun) {
        return new BackfillRunner(nhlApiService, seasonBackfillService, shlSyncService, context, league, SEASON, dryRun);
    }

    private static ShlSyncService.SyncOutcome outcome(int failedGames) {
        return new ShlSyncService.SyncOutcome("SHL-" + SEASON, 364, 364 - failedGames, failedGames, 400, 0);
    }
}
