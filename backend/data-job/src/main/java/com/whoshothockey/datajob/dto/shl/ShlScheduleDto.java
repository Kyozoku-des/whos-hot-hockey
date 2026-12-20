package com.whoshothockey.datajob.dto.shl;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

import java.util.List;

/**
 * {@code GET https://www.shl.se/api/sports-v2/game-schedule?seasonUuid=…&seriesUuid=…&gameTypeUuid=…}:
 * every game of one season, series and game type.
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ShlScheduleDto {

    private List<Game> gameInfo;

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Game {
        /** Ten lowercase alphanumerics, e.g. {@code "ks9ifw7p46"}. */
        private String uuid;
        /** UTC start, e.g. {@code "2026-12-19T14:15:00.000Z"}. */
        private String rawStartDateTime;
        /** Swedish local start, e.g. {@code "2026-12-19 15:15:00"}. */
        private String startDateTime;
        /** {@code pre-game}, {@code live} or {@code post-game}. */
        private String state;
        private Boolean overtime;
        private Boolean shootout;
        private TeamInfo homeTeamInfo;
        private TeamInfo awayTeamInfo;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TeamInfo {
        /** StatNet team code, e.g. {@code "SAIK"}; the same code box scores and standings use. */
        private String code;
        /** Goals as text: a number once the game has started, {@code "N/A"} before. */
        private String score;
    }
}
