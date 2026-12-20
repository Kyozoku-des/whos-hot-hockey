package com.whoshothockey.datajob.service.shl;

import org.junit.jupiter.api.Test;
import org.springframework.scheduling.TaskScheduler;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ShlSchedulingServiceTest {

    private final ShlSyncService sync = mock(ShlSyncService.class);

    @Test
    void fullSyncRunsOnceInTheNightlyHourSwedishTime() {
        // 03:10 UTC is 04:10 in Stockholm in winter
        MutableClock clock = new MutableClock(Instant.parse("2026-12-21T03:10:00Z"));
        ShlSchedulingService service = service(clock);
        when(sync.syncCurrentSeason(true)).thenReturn(Optional.of(outcome()));

        assertTrue(service.fullSyncDue());
        service.tick();
        verify(sync).syncCurrentSeason(true);

        clock.now = Instant.parse("2026-12-21T03:20:00Z");
        assertFalse(service.fullSyncDue(), "one full sync per night");

        clock.now = Instant.parse("2026-12-22T03:05:00Z");
        assertTrue(service.fullSyncDue(), "the next night runs one again");
    }

    @Test
    void otherHoursRunIncrementalSyncs() {
        ShlSchedulingService service = service(new MutableClock(Instant.parse("2026-12-21T18:00:00Z")));

        assertFalse(service.fullSyncDue());
        service.tick();
        verify(sync).syncCurrentSeason(false);
    }

    @Test
    void failedFullSyncIsTriedAgainNextTick() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-21T03:10:00Z"));
        ShlSchedulingService service = service(clock);
        when(sync.syncCurrentSeason(true)).thenThrow(new IllegalStateException("shl.se down"));

        assertDoesNotThrow(service::tick);
        clock.now = Instant.parse("2026-12-21T03:20:00Z");
        assertTrue(service.fullSyncDue());
    }

    private ShlSchedulingService service(Clock clock) {
        return new ShlSchedulingService(mock(TaskScheduler.class), sync, Duration.ofMinutes(10), 4, clock);
    }

    private static ShlSyncService.SyncOutcome outcome() {
        return new ShlSyncService.SyncOutcome("SHL-20262027", 0, 0, 0, 0, 0);
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
