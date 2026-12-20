package com.whoshothockey.datajob.dto.shl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

/**
 * {@code GET https://www.shl.se/api/gameday/team-standings/{ssgtUuid}}: the league table.
 * {@code W} counts regulation wins only; overtime and shootout wins are {@code OTW}, so
 * {@code P = 3·W + 2·OTW + OTL}.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ShlStandingsDto {

    private List<Row> leagueStandings;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Row {
        /** StatNet team code. */
        private String id;
        private Integer rank;
        @JsonProperty("GP")
        private Integer gamesPlayed;
        @JsonProperty("W")
        private Integer regulationWins;
        @JsonProperty("OTW")
        private Integer overtimeWins;
        @JsonProperty("OTL")
        private Integer overtimeLosses;
        @JsonProperty("L")
        private Integer losses;
        @JsonProperty("P")
        private Integer points;
        @JsonProperty("GF")
        private Integer goalsFor;
        @JsonProperty("GA")
        private Integer goalsAgainst;
        private Info info;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Info {
        private TeamInfo teamInfo;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TeamInfo {
        /** Logo URL. */
        private String teamMedia;
        private TeamNames teamNames;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TeamNames {
        @JsonProperty("long")
        private String longName;
    }
}
