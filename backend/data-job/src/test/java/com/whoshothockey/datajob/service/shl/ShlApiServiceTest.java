package com.whoshothockey.datajob.service.shl;

import com.whoshothockey.datajob.dto.shl.ShlLayoutInfoDto;
import com.whoshothockey.datajob.dto.shl.ShlScheduleDto;
import com.whoshothockey.datajob.service.ApiClient;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class ShlApiServiceTest {

    private final ApiClient apiClient = mock(ApiClient.class);
    private final ShlApiService service = new ShlApiService("https://shl.test/api", apiClient);

    @Test
    void scheduleIsRequestedForTheSeasonSeriesAndGameType() {
        ShlScheduleDto schedule = new ShlScheduleDto();
        when(apiClient.get(any(), any())).thenReturn(schedule);
        ShlLayoutInfoDto.Ssgt ssgt = ShlMapper.regularSeasonsLatestFirst(ShlFixtures.seasons()).getFirst();

        assertEquals(0, service.getSchedule(ssgt).size());
        verify(apiClient).get(eq("https://shl.test/api/sports-v2/game-schedule?seasonUuid=season2026"
                + "&seriesUuid=series0shl&gameTypeUuid=type00regu&gamePlace=all&played=all"), any());
    }

    @Test
    void boxScoreRefusesAMalformedGameUuid() {
        assertThrows(IllegalArgumentException.class, () -> service.getBoxScore("../../admin"));
        assertThrows(IllegalArgumentException.class, () -> service.getBoxScore(null));
        verifyNoInteractions(apiClient);
    }

    @Test
    void boxScoreUrlCarriesTheGameUuid() {
        service.getBoxScore("ks9ifw7p46");
        verify(apiClient).get(eq("https://shl.test/api/gameday/boxscore/ks9ifw7p46"), any());
    }
}
