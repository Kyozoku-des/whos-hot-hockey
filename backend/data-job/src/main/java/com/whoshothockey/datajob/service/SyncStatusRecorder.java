package com.whoshothockey.datajob.service;

import com.whoshothockey.domain.League;
import com.whoshothockey.domain.entity.SyncStatus;
import com.whoshothockey.domain.repository.SyncStatusRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Stores when a stats sync last finished, for the site's "Stats last updated" line.
 * <p>
 * Only called once a sync has run to the end: a run-level failure (standings request, lost
 * database, stop request) throws before it, and a sync skipped for the season lock never calls it.
 * Record-level skips do not hold it back, since a skipped record keeps its previous valid row.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SyncStatusRecorder {

    private final SyncStatusRepository syncStatusRepository;

    /** Records that the current-season NHL stats sync has just finished. */
    public void statsSynced() {
        statsSynced(League.NHL);
    }

    /** Records that a league's current-season stats sync has just finished. */
    public void statsSynced(League league) {
        try {
            syncStatusRepository.save(new SyncStatus(league.statsSyncName(), Instant.now()));
        } catch (RuntimeException e) {
            IngestionFailures.rethrowIfFatal(e);
            // The data is written either way; only the shown timestamp lags until the next sync.
            log.warn("Could not record the stats sync time: {}", e.getMessage());
        }
    }
}
