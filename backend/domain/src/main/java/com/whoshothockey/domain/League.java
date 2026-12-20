package com.whoshothockey.domain;

import java.util.Locale;

/**
 * A hockey league the site covers, and how its seasons are keyed in storage.
 * <p>
 * Every table is season scoped, so a league is told apart by its season key rather than a column
 * of its own: the NHL keeps the plain season id ({@code "20262027"}), other leagues prefix it
 * ({@code "SHL-20262027"}). API callers always pass and receive the plain season id together with
 * a league.
 */
public enum League {

    NHL("", 2) {
        @Override
        public int regularSeasonGames(int startYear) {
            if (startYear >= 2026) {
                return 84;
            }
            return switch (startYear) {
                case 1994, 2012 -> 48;
                case 2020 -> 56;
                default -> 82;
            };
        }
    },
    SHL("SHL-", 3) {
        @Override
        public int regularSeasonGames(int startYear) {
            return 52;
        }
    };

    private final String keyPrefix;
    private final int pointsForWin;

    League(String keyPrefix, int pointsForWin) {
        this.keyPrefix = keyPrefix;
        this.pointsForWin = pointsForWin;
    }

    /**
     * Number of regular-season games each team plays.
     *
     * @param startYear first calendar year of the season, e.g. 2026 for 2026-27
     * @return games per team
     */
    public abstract int regularSeasonGames(int startYear);

    /** Standings points for a win: 2 in the NHL, 3 (for a regulation win) in the SHL. */
    public int pointsForWin() {
        return pointsForWin;
    }

    /** Lower-case name used in URLs and request parameters, e.g. {@code "shl"}. */
    /**
     * Standings points for one game: a win after overtime or a shootout is worth 2 in every
     * league, a regulation win {@link #pointsForWin()}, an overtime or shootout loss 1.
     */
    public int gamePoints(boolean won, boolean overtime, boolean overtimeLoss) {
        if (won) {
            return overtime ? 2 : pointsForWin;
        }
        return overtimeLoss ? 1 : 0;
    }

    public String code() {
        return name().toLowerCase(Locale.ROOT);
    }

    /**
     * The storage key of a season in this league.
     *
     * @param seasonId plain season id, e.g. {@code "20262027"}, or a key already in this league
     * @return the key stored in {@code season_id} columns
     */
    public String seasonKey(String seasonId) {
        if (seasonId == null || keyPrefix.isEmpty() || seasonId.startsWith(keyPrefix)) {
            return seasonId;
        }
        return keyPrefix + seasonId;
    }

    /**
     * The plain season id of a storage key.
     *
     * @param seasonKey value of a {@code season_id} column
     * @return the season id without any league prefix
     */
    public static String seasonId(String seasonKey) {
        if (seasonKey == null) {
            return null;
        }
        return seasonKey.substring(of(seasonKey).keyPrefix.length());
    }

    /**
     * The league a storage key belongs to.
     *
     * @param seasonKey value of a {@code season_id} column
     * @return its league; a key without a known prefix is an NHL season
     */
    public static League of(String seasonKey) {
        if (seasonKey != null) {
            for (League league : values()) {
                if (!league.keyPrefix.isEmpty() && seasonKey.startsWith(league.keyPrefix)) {
                    return league;
                }
            }
        }
        return NHL;
    }

    /**
     * Regular-season length for a storage key.
     *
     * @param seasonKey value of a {@code season_id} column; null or malformed falls back to the
     *                  league's default length
     * @return games per team
     */
    public static int regularSeasonGamesOf(String seasonKey) {
        League league = of(seasonKey);
        try {
            return league.regularSeasonGames(Integer.parseInt(seasonId(seasonKey).substring(0, 4)));
        } catch (RuntimeException e) {
            return league.regularSeasonGames(0);
        }
    }

    /**
     * Parses a request parameter.
     *
     * @param code league code, any case; null or blank means the NHL
     * @return the league
     * @throws IllegalArgumentException for an unknown league
     */
    public static League fromCode(String code) {
        if (code == null || code.isBlank()) {
            return NHL;
        }
        return valueOf(code.trim().toUpperCase(Locale.ROOT));
    }

    /**
     * Sync status row name for this league's stats sync: {@code "stats"} for the NHL (unchanged),
     * {@code "stats-shl"} for the SHL.
     */
    public String statsSyncName() {
        return this == NHL ? "stats" : "stats-" + code();
    }
}
