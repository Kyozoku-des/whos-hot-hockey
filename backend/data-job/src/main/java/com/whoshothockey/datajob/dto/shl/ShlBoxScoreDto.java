package com.whoshothockey.datajob.dto.shl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;
import java.util.Map;

/**
 * {@code GET https://www.shl.se/api/gameday/boxscore/{gameUuid}}: per-player lines of one game.
 * Every player dressed for the game is listed, including those who did not get on the ice.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ShlBoxScoreDto {

    /** Skater lines. */
    private Sides<List<SkaterLine>> stats;
    /** Goalie lines. */
    private Sides<List<GoalieLine>> gkStats;
    /** Skater names by StatNet player id. */
    private Sides<Map<String, Name>> players;
    /** Goalie names by StatNet player id. */
    private Sides<Map<String, Name>> goalkeepers;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Sides<T> {
        private T homeTeamValue;
        private T awayTeamValue;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SkaterLine {
        /** {@code CE}, {@code LW}, {@code RW}, {@code LD} or {@code RD}. */
        @JsonProperty("POS")
        private String position;
        @JsonProperty("G")
        private Integer goals;
        @JsonProperty("A")
        private Integer assists;
        @JsonProperty("+/-")
        private Integer plusMinus;
        @JsonProperty("SOG")
        private Integer shots;
        /** {@code "mm:ss"}; {@code "00:00"} for a player who was dressed but did not play. */
        @JsonProperty("TOI")
        private String timeOnIce;
        private Info info;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GoalieLine {
        @JsonProperty("GA")
        private Integer goalsAgainst;
        @JsonProperty("SOGA")
        private Integer shotsAgainst;
        @JsonProperty("SVS")
        private Integer saves;
        private Info info;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Info {
        private Long playerId;
        private String teamId;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Name {
        private String firstName;
        private String lastName;
    }
}
