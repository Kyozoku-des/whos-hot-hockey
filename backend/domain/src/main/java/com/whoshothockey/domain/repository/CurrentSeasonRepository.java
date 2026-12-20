package com.whoshothockey.domain.repository;

import com.whoshothockey.domain.entity.CurrentSeason;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for CurrentSeason entity operations.
 */
public interface CurrentSeasonRepository extends JpaRepository<CurrentSeason, Long> {

    /**
     * Find a league's currently active season.
     *
     * @param league league name, e.g. {@code "NHL"}
     * @return active season record if present
     */
    Optional<CurrentSeason> findByLeagueAndIsActiveTrue(String league);

    /**
     * Find all of a league's seasons currently marked active.
     * There should only ever be one per league, but this exists so callers can detect and repair
     * the invariant violation (multiple active rows) rather than fail on the derived
     * single-result query above.
     *
     * @param league league name, e.g. {@code "NHL"}
     * @return the league's season records marked active
     */
    List<CurrentSeason> findAllByLeagueAndIsActiveTrue(String league);

    /**
     * Find season by season ID.
     *
     * @param seasonId season identifier
     * @return season record matching the provided identifier, if present
     */
    Optional<CurrentSeason> findBySeasonId(String seasonId);
}
