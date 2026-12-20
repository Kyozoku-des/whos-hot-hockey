package com.whoshothockey.api.service;

import com.whoshothockey.domain.League;

/**
 * Regular-season length and "on pace for" projections.
 */
public final class SeasonPace {

    private SeasonPace() {}

    /**
     * Number of regular-season games each team plays in a season.
     *
     * @param seasonId season storage key, e.g. "20252026" or "SHL-20252026"; null or malformed
     *                 falls back to the league's usual length (82 in the NHL)
     * @return games per team in the regular season
     */
    public static int regularSeasonGames(String seasonId) {
        return League.regularSeasonGamesOf(seasonId);
    }

    /**
     * Points at the end of the season if the current points-per-game rate holds.
     *
     * @param points points so far
     * @param gamesPlayed games played so far
     * @param seasonGames regular-season length
     * @return projected season points, or null before the first game
     */
    public static Integer projectedPoints(Integer points, Integer gamesPlayed, int seasonGames) {
        if (points == null || gamesPlayed == null || gamesPlayed <= 0) {
            return null;
        }
        return projectedPointsAtRate(points, (double) points / gamesPlayed, seasonGames - gamesPlayed);
    }

    /**
     * Points at the end of the season if a points-per-game rate holds for the games left.
     *
     * @param points points so far
     * @param pointsPerGame rate to extend, e.g. the season or last-10 average
     * @param gamesLeft games still to play; negative counts as none
     * @return points plus the rate times the games left, or null without points or a rate
     */
    public static Integer projectedPointsAtRate(Integer points, Double pointsPerGame, int gamesLeft) {
        if (points == null || pointsPerGame == null) {
            return null;
        }
        return (int) Math.round(points + pointsPerGame * Math.max(0, gamesLeft));
    }
}
