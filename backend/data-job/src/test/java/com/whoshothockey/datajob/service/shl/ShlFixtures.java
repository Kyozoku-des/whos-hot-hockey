package com.whoshothockey.datajob.service.shl;

import com.whoshothockey.datajob.dto.shl.ShlBoxScoreDto;
import com.whoshothockey.datajob.dto.shl.ShlLayoutInfoDto;
import com.whoshothockey.datajob.dto.shl.ShlScheduleDto;
import com.whoshothockey.datajob.dto.shl.ShlStandingsDto;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * A small hand-made SHL season in the shape of the shl.se API (src/test/resources/shl): three
 * teams, three finished games (regulation, overtime, shootout) and one still to play.
 */
public final class ShlFixtures {

    public static final String SEASON_KEY = "SHL-20262027";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ShlFixtures() {}

    public static List<ShlLayoutInfoDto.Ssgt> seasons() {
        List<ShlLayoutInfoDto> layout = read("layout-info.json", new TypeReference<>() {});
        return layout.getFirst().getOriginalSeasonSeriesGameTypeTeams();
    }

    public static List<ShlScheduleDto.Game> schedule() {
        return read("schedule.json", new TypeReference<ShlScheduleDto>() {}).getGameInfo();
    }

    public static List<ShlStandingsDto.Row> standings() {
        return read("standings.json", new TypeReference<ShlStandingsDto>() {}).getLeagueStandings();
    }

    public static ShlBoxScoreDto boxScore(String gameUuid) {
        return read("boxscore-" + gameUuid + ".json", new TypeReference<>() {});
    }

    private static <T> T read(String name, TypeReference<T> type) {
        try (InputStream in = ShlFixtures.class.getResourceAsStream("/shl/" + name)) {
            if (in == null) {
                throw new IllegalArgumentException("no fixture " + name);
            }
            return MAPPER.readValue(in, type);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
