package com.whoshothockey.datajob.config;

import com.whoshothockey.datajob.dto.shl.ShlLayoutInfoDto;
import com.whoshothockey.datajob.exception.BackfillValidationException;
import com.whoshothockey.datajob.model.BackfillRequest;
import com.whoshothockey.datajob.model.BackfillSummary;
import com.whoshothockey.datajob.service.NhlApiService;
import com.whoshothockey.datajob.service.SeasonBackfillService;
import com.whoshothockey.datajob.service.shl.ShlSyncService;
import com.whoshothockey.domain.League;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Entry point for the historical season backfill (contracts/cli-contract.md), activated by the
 * {@code backfill} Spring profile:
 * <pre>
 *   java -jar data-job.jar --spring.profiles.active=backfill --backfill.season=20242025
 *   java -jar data-job.jar --spring.profiles.active=backfill --backfill.league=shl --backfill.season=20242025
 * </pre>
 * Mirrors {@link InitialLoadRunner}'s profile-activated {@link CommandLineRunner} pattern. Sets the
 * process exit code (FR-009) so the caller — a maintainer or an automated invocation — can act on
 * the result without parsing log output.
 */
@Slf4j
@Component
@Profile("backfill")
public class BackfillRunner implements CommandLineRunner {

    private static final int EXIT_SUCCESS = 0;
    private static final int EXIT_VALIDATION_FAILED = 1;
    private static final int EXIT_UPSTREAM_FAILURE = 2;
    private static final int EXIT_ALREADY_RUNNING = 3;

    private final NhlApiService nhlApiService;
    private final SeasonBackfillService seasonBackfillService;
    private final ShlSyncService shlSyncService;
    private final ConfigurableApplicationContext context;
    private final String league;
    private final String seasonId;
    private final boolean dryRun;

    @Autowired
    public BackfillRunner(NhlApiService nhlApiService,
                          SeasonBackfillService seasonBackfillService,
                          ShlSyncService shlSyncService,
                          ConfigurableApplicationContext context,
                          @Value("${backfill.league:nhl}") String league,
                          @Value("${backfill.season:}") String seasonId,
                          @Value("${backfill.dry-run:false}") boolean dryRun) {
        this.nhlApiService = nhlApiService;
        this.seasonBackfillService = seasonBackfillService;
        this.shlSyncService = shlSyncService;
        this.context = context;
        this.league = league;
        this.seasonId = seasonId;
        this.dryRun = dryRun;
    }

    /** An NHL backfill runner. */
    BackfillRunner(NhlApiService nhlApiService, SeasonBackfillService seasonBackfillService,
                   ConfigurableApplicationContext context, String seasonId, boolean dryRun) {
        this(nhlApiService, seasonBackfillService, null, context, "nhl", seasonId, dryRun);
    }

    @Override
    public void run(String... args) {
        exit(execute());
    }

    /**
     * Validates the request, runs the backfill and maps the outcome to a process exit code.
     *
     * @return the exit code defined in contracts/cli-contract.md
     */
    int execute() {
        League target;
        try {
            target = League.fromCode(league);
        } catch (IllegalArgumentException e) {
            log.error("Backfill request rejected: unknown league '{}'", league);
            return EXIT_VALIDATION_FAILED;
        }
        if (target == League.SHL) {
            return executeShl();
        }

        BackfillRequest request;
        try {
            request = BackfillRequest.validate(seasonId, nhlApiService.getSeasons());
        } catch (BackfillValidationException e) {
            log.error("Backfill request rejected: {}", e.getMessage());
            return EXIT_VALIDATION_FAILED;
        } catch (RuntimeException e) {
            log.error("Fatal: could not load the season list to validate {}: {}", seasonId, e.getMessage(), e);
            return EXIT_UPSTREAM_FAILURE;
        }

        log.info("Starting backfill for season {} (dryRun={})", request.seasonId(), dryRun);

        BackfillSummary summary;
        try {
            summary = seasonBackfillService.run(request, dryRun);
        } catch (SeasonBackfillService.AlreadyRunningException e) {
            log.error(e.getMessage());
            return EXIT_ALREADY_RUNNING;
        } catch (RuntimeException e) {
            log.error("Fatal: backfill for season {} aborted: {}", request.seasonId(), e.getMessage(), e);
            return EXIT_UPSTREAM_FAILURE;
        }

        log.info("\n{}", summary.render());
        return summary.success() ? EXIT_SUCCESS : EXIT_UPSTREAM_FAILURE;
    }

    /**
     * Loads one SHL regular season: every box score of the season, written like the live SHL sync
     * but without changing the active season.
     */
    int executeShl() {
        ShlLayoutInfoDto.Ssgt ssgt;
        try {
            ssgt = shlSyncService.findSeason(seasonId);
        } catch (IllegalArgumentException e) {
            log.error("Backfill request rejected: {}", e.getMessage());
            return EXIT_VALIDATION_FAILED;
        } catch (RuntimeException e) {
            log.error("Fatal: could not load the SHL season list to validate {}: {}", seasonId, e.getMessage(), e);
            return EXIT_UPSTREAM_FAILURE;
        }
        if (dryRun) {
            log.info("Dry run: SHL season {} exists and would be loaded", seasonId);
            return EXIT_SUCCESS;
        }

        log.info("Starting SHL backfill for season {}", seasonId);
        Optional<ShlSyncService.SyncOutcome> outcome;
        try {
            outcome = shlSyncService.backfillSeason(ssgt);
        } catch (RuntimeException e) {
            log.error("Fatal: SHL backfill for season {} aborted: {}", seasonId, e.getMessage(), e);
            return EXIT_UPSTREAM_FAILURE;
        }
        if (outcome.isEmpty()) {
            log.error("SHL season {} is being written by another job", seasonId);
            return EXIT_ALREADY_RUNNING;
        }
        ShlSyncService.SyncOutcome done = outcome.get();
        log.info("SHL backfill of {}: {} completed games, {} box scores, {} pending, {} players, {} skipped",
                done.seasonKey(), done.games(), done.boxScores(), done.failedGames(), done.players(),
                done.skippedPlayers());
        return done.complete() ? EXIT_SUCCESS : EXIT_UPSTREAM_FAILURE;
    }

    private void exit(int code) {
        System.exit(SpringApplication.exit(context, () -> code));
    }
}
