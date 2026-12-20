package com.whoshothockey.datajob.service;

import com.whoshothockey.datajob.exception.PlayerStatisticsException;
import com.whoshothockey.datajob.service.shl.ShlSyncService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link InitialDataLoadService}.
 */
@ExtendWith(MockitoExtension.class)
class InitialDataLoadServiceTest {

    @Mock
    private DataSyncService dataSyncService;

    @Mock
    private SyncStatusRecorder syncStatus;

    @Mock
    private ShlSyncService shlSyncService;

    private InitialDataLoadService initialDataLoadService;

    @BeforeEach
    void setUp() {
        when(dataSyncService.getSeasonId()).thenReturn("20252026");
        initialDataLoadService = new InitialDataLoadService(dataSyncService, TestSeasonLocks.available(), syncStatus,
                shlSyncService);
    }

    @Test
    void loadFullSeason_callsSyncPlayers() throws PlayerStatisticsException {
        initialDataLoadService.loadFullSeason();

        var order = org.mockito.Mockito.inOrder(dataSyncService);
        order.verify(dataSyncService).initialize();
        order.verify(dataSyncService).syncTeams();
        order.verify(dataSyncService).syncPlayers();
        verify(syncStatus).statsSynced();
    }

    @Test
    void loadFullSeason_handlesApiFailureGracefully() throws PlayerStatisticsException {
        doThrow(new IllegalStateException("standings unavailable"))
                .when(dataSyncService).syncPlayers();

        assertDoesNotThrow(() -> initialDataLoadService.loadFullSeason());
        verify(syncStatus, never()).statsSynced();
    }

    @Test
    void loadFullSeason_writesNothingWhileAnotherJobWritesTheSeason() throws PlayerStatisticsException {
        initialDataLoadService = new InitialDataLoadService(dataSyncService, TestSeasonLocks.heldElsewhere(), syncStatus,
                shlSyncService);

        initialDataLoadService.loadFullSeason();

        verify(dataSyncService, never()).syncTeams();
        verify(dataSyncService, never()).syncPlayers();
        verify(syncStatus, never()).statsSynced();
    }

    @Test
    void loadFullSeason_loadsTheShlSeasonAfterTheNhlSeason() throws PlayerStatisticsException {
        initialDataLoadService.loadFullSeason();

        var order = org.mockito.Mockito.inOrder(dataSyncService, shlSyncService);
        order.verify(dataSyncService).syncPlayers();
        order.verify(shlSyncService).syncCurrentSeason(true);
    }

    @Test
    void loadFullSeason_loadsTheShlSeasonEvenWhenTheNhlLoadFails() throws PlayerStatisticsException {
        doThrow(new IllegalStateException("standings unavailable"))
                .when(dataSyncService).syncPlayers();

        initialDataLoadService.loadFullSeason();

        verify(shlSyncService).syncCurrentSeason(true);
    }

    @Test
    void loadFullSeason_survivesAnShlFailure() {
        when(shlSyncService.syncCurrentSeason(true)).thenThrow(new IllegalStateException("shl.se unavailable"));

        assertDoesNotThrow(() -> initialDataLoadService.loadFullSeason());
        verify(syncStatus).statsSynced();
    }
}
