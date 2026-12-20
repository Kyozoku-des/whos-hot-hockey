package com.whoshothockey.api.controller;

import com.whoshothockey.api.config.GlobalExceptionHandler;
import com.whoshothockey.api.config.LeagueConverter;
import com.whoshothockey.api.dto.StatusDto;
import com.whoshothockey.api.service.ScoreboardService;
import com.whoshothockey.api.service.StatusService;
import com.whoshothockey.api.service.TeamService;
import com.whoshothockey.domain.League;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The {@code league} request parameter shared by every endpoint. */
@WebMvcTest({TeamController.class, GameController.class, StatusController.class})
@ContextConfiguration(classes = {TeamController.class, GameController.class, StatusController.class,
        GlobalExceptionHandler.class, LeagueConverter.class})
class LeagueParameterTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TeamService teamService;
    @MockitoBean
    private ScoreboardService scoreboardService;
    @MockitoBean
    private StatusService statusService;

    @Test
    void lowerCaseLeagueSelectsTheShl() throws Exception {
        when(teamService.getTeamStandings(League.SHL, "20252026")).thenReturn(List.of());

        mockMvc.perform(get("/api/teams/standings").param("league", "shl").param("season", "20252026"))
                .andExpect(status().isOk());

        verify(teamService).getTeamStandings(League.SHL, "20252026");
    }

    @Test
    void missingLeagueMeansTheNhl() throws Exception {
        mockMvc.perform(get("/api/teams/standings")).andExpect(status().isOk());

        verify(teamService).getTeamStandings(League.NHL, null);
    }

    @Test
    void unknownLeagueIsABadRequest() throws Exception {
        mockMvc.perform(get("/api/teams/standings").param("league", "khl"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.parameter").value("league"));

        verifyNoInteractions(teamService);
    }

    @Test
    void shlScoreboardIsEmpty() throws Exception {
        mockMvc.perform(get("/api/games/latest").param("league", "shl"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.games", hasSize(0)))
                .andExpect(jsonPath("$.live").value(false));

        verifyNoInteractions(scoreboardService);
    }

    @Test
    void statusIsPerLeague() throws Exception {
        when(statusService.getStatus(League.SHL)).thenReturn(new StatusDto("2026-12-20T21:00:00Z"));

        mockMvc.perform(get("/api/status").param("league", "shl"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statsUpdatedAt").value("2026-12-20T21:00:00Z"));
    }
}
