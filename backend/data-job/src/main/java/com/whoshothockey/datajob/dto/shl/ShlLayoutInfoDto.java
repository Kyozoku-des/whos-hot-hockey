package com.whoshothockey.datajob.dto.shl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

/**
 * One element of {@code GET https://www.shl.se/api/statistics-v2/layout-info}, which returns a
 * list. Only the season/series/game-type index is used.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ShlLayoutInfoDto {

    /** Every season, series and game type the site has statistics for ("ssgt"). */
    private List<Ssgt> originalSeasonSeriesGameTypeTeams;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Ssgt {
        private String ssgtUuid;
        /** {@code active} or {@code closed}. */
        private String state;
        private Ref season;
        private Ref series;
        private Ref gameType;
    }

    /**
     * A season, series or game type. {@code code} is e.g. {@code "2026"} for 2026/2027,
     * {@code "SHL"} for the series and {@code "regular"} for the regular season.
     */
    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Ref {
        private String uuid;
        private String code;
        private String name;
    }
}
