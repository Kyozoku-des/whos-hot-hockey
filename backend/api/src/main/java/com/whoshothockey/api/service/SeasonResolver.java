package com.whoshothockey.api.service;

import com.whoshothockey.domain.League;
import com.whoshothockey.domain.entity.CurrentSeason;
import com.whoshothockey.domain.repository.CurrentSeasonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Resolves the optional {@code season} request parameter shared by every endpoint.
 */
@Component
@RequiredArgsConstructor
public class SeasonResolver {

    private final CurrentSeasonRepository currentSeasonRepository;

    /**
     * Returns the requested NHL season, or the active NHL season when none was given.
     *
     * @see #resolve(League, String)
     */
    public String resolve(String season) {
        return resolve(League.NHL, season);
    }

    /**
     * Returns the storage key of the requested season, or of the league's active season when none
     * was given.
     *
     * @param league league to look in
     * @param season plain season identifier, e.g. "20252026", or null/blank to auto-detect the
     *               league's active season
     * @return the season key to query, or null when none was given and the league has no active
     *         season
     */
    public String resolve(League league, String season) {
        if (season != null && !season.isBlank()) {
            return league.seasonKey(season);
        }
        return currentSeasonRepository.findByLeagueAndIsActiveTrue(league.name())
                .map(CurrentSeason::getSeasonId)
                .orElse(null);
    }
}
