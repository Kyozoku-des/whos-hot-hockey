package com.whoshothockey.datajob.service;

import com.whoshothockey.datajob.service.shl.ShlSyncService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/**
 * Performs a full initial load of season data by delegating to {@link DataSyncService}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InitialDataLoadService {

    private final DataSyncService dataSyncService;
    private final BackfillLockService seasonLock;
    private final SyncStatusRecorder syncStatus;
    private final ShlSyncService shlSyncService;

    /**
     * Loads all player data for the current season.
     * Record-level failures are skipped and reported by the sync itself; a run-level failure (for
     * example the standings request) is logged without rethrowing. A stop request propagates.
     * The current SHL season is loaded afterwards, whatever the outcome of the NHL load.
     */
    public void loadFullSeason() {
        loadNhlSeason();
        loadShlSeason();
    }

    private void loadNhlSeason() {
        Instant start = Instant.now();
        log.info("Initial full-season data load started at {}", start);

        try {
            dataSyncService.initialize();
            String seasonId = dataSyncService.getSeasonId();
            boolean ran = seasonLock.runExclusively(seasonId, () -> {
                log.info("Syncing team standings...");
                dataSyncService.syncTeams();

                log.info("Syncing player data...");
                dataSyncService.syncPlayers();
            });
            if (!ran) {
                log.error("Initial data load skipped: season {} is being written by another job", seasonId);
                return;
            }
            syncStatus.statsSynced();
        } catch (RuntimeException e) {
            IngestionFailures.rethrowIfFatal(e);
            log.error("Initial data load failed: {}", e.getMessage(), e);
            return;
        }

        Instant end = Instant.now();
        Duration duration = Duration.between(start, end);
        log.info("Initial full-season data load completed at {}. Total duration: {} seconds",
                end, duration.toSeconds());
    }

    /**
     * Loads the current SHL season after the NHL one. A failure is logged without rethrowing; the
     * live daemon's next SHL sync catches up. A stop request propagates.
     */
    void loadShlSeason() {
        Instant start = Instant.now();
        log.info("Initial SHL season load started");
        try {
            shlSyncService.syncCurrentSeason(true).ifPresentOrElse(
                    outcome -> log.info("Initial SHL season load of {} completed in {} seconds",
                            outcome.seasonKey(), Duration.between(start, Instant.now()).toSeconds()),
                    () -> log.error("Initial SHL load skipped: the season is being written by another job"));
        } catch (RuntimeException e) {
            IngestionFailures.rethrowIfFatal(e);
            log.error("Initial SHL load failed: {}", e.getMessage(), e);
        }
    }
}
