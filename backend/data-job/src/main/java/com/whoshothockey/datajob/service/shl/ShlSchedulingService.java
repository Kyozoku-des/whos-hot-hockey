package com.whoshothockey.datajob.service.shl;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.ScheduledFuture;

/**
 * Keeps the current SHL season up to date in the live daemon.
 * <p>
 * Every {@code shl.sync.interval} (10 minutes by default) an incremental sync writes the table, the
 * schedule and the box scores of games finished since the last sync. Once a night, in the
 * {@code shl.sync.full-hour} hour Swedish time, a full sync refetches every box score of the season
 * so corrections made after a game reach the site. Runs never overlap: the next one is scheduled
 * from the end of the previous one.
 */
@Slf4j
@Service
@Profile("!test & !initial-load & !backfill")
public class ShlSchedulingService {

    static final ZoneId SWEDEN = ZoneId.of("Europe/Stockholm");

    private final TaskScheduler taskScheduler;
    private final ShlSyncService shlSyncService;
    private final Duration interval;
    private final int fullHour;
    private final Clock clock;
    private ScheduledFuture<?> task;
    private Instant lastFull;

    @Autowired
    public ShlSchedulingService(TaskScheduler taskScheduler, ShlSyncService shlSyncService,
                                @Value("${shl.sync.interval:10m}") Duration interval,
                                @Value("${shl.sync.full-hour:4}") int fullHour) {
        this(taskScheduler, shlSyncService, interval, fullHour, Clock.systemUTC());
    }

    ShlSchedulingService(TaskScheduler taskScheduler, ShlSyncService shlSyncService, Duration interval,
                         int fullHour, Clock clock) {
        this.taskScheduler = taskScheduler;
        this.shlSyncService = shlSyncService;
        this.interval = interval;
        this.fullHour = fullHour;
        this.clock = clock;
    }

    @EventListener(ApplicationReadyEvent.class)
    public synchronized void init() {
        // A minute after start, so the NHL's first sync gets its requests out first
        task = taskScheduler.scheduleWithFixedDelay(this::tick, clock.instant().plusSeconds(60), interval);
    }

    /** One scheduled run; never throws, since a periodic task that throws is not run again. */
    void tick() {
        boolean full = fullSyncDue();
        try {
            shlSyncService.syncCurrentSeason(full).ifPresent(outcome -> {
                if (full) {
                    lastFull = clock.instant();
                }
            });
        } catch (Exception e) {
            log.error("[shl] {} sync failed; retrying in {}", full ? "Full" : "Incremental", interval, e);
        }
    }

    /** Whether this run should be the nightly full sync. */
    boolean fullSyncDue() {
        Instant now = clock.instant();
        boolean inHour = now.atZone(SWEDEN).getHour() == fullHour;
        return inHour && (lastFull == null || Duration.between(lastFull, now).toHours() >= 12);
    }

    @EventListener(ContextClosedEvent.class)
    public synchronized void stop() {
        if (task != null) {
            task.cancel(true);
        }
    }
}
