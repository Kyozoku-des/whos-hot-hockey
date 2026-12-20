package com.whoshothockey.datajob.service.shl;

import com.whoshothockey.datajob.dto.nhlapi.GameDto;
import com.whoshothockey.datajob.dto.nhlapi.GameState;
import com.whoshothockey.datajob.dto.shl.ShlLayoutInfoDto;
import com.whoshothockey.datajob.dto.shl.ShlScheduleDto;
import com.whoshothockey.domain.entity.GameLog;
import com.whoshothockey.domain.entity.Team;
import com.whoshothockey.domain.entity.TeamGame;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShlMapperTest {

    @Test
    void gameIdIsTheBase36ValueOfTheUuid() {
        assertEquals(Long.parseLong("ks9ifw7p46", 36), ShlMapper.gameId("ks9ifw7p46"));
        // Far above NHL game ids, which are around 2·10⁹
        assertTrue(ShlMapper.gameId("0000000001") < 10 && ShlMapper.gameId("ks9ifw7p46") > 10_000_000_000L);
    }

    @Test
    void seasonIdComesFromTheSeasonCode() {
        ShlLayoutInfoDto.Ref season = new ShlLayoutInfoDto.Ref();
        season.setCode("2026");
        assertEquals("20262027", ShlMapper.seasonId(season));
        season.setCode("next");
        assertNull(ShlMapper.seasonId(season));
    }

    @Test
    void regularSeasonsAreSHLOnlyAndLatestFirst() {
        List<ShlLayoutInfoDto.Ssgt> seasons = ShlMapper.regularSeasonsLatestFirst(ShlFixtures.seasons());

        assertEquals(List.of("cur0000reg", "old0000reg"), seasons.stream().map(ShlLayoutInfoDto.Ssgt::getSsgtUuid).toList());
    }

    @Test
    void gameStatesOfBothSpellingsMapToTheWritersVocabulary() {
        assertEquals(GameState.FINAL, ShlMapper.gameState("post-game"));
        assertEquals(GameState.FINAL, ShlMapper.gameState("post_game"));
        assertEquals(GameState.FUT, ShlMapper.gameState("pre-game"));
        assertEquals(GameState.LIVE, ShlMapper.gameState("live"));
        assertEquals(GameState.UNKNOWN, ShlMapper.gameState("postponed"));
        assertEquals(GameState.UNKNOWN, ShlMapper.gameState(null));
    }

    @Test
    void scheduleGamesBecomeRegularSeasonGamesWithTheirOutcome() {
        Map<String, GameDto> games = games();

        GameDto regulation = games.get("testgame01");
        assertEquals(ShlMapper.gameId("testgame01"), regulation.getId());
        assertEquals("2026-09-19", regulation.getGameDate());
        assertEquals("2026-09-19T13:15:00.000Z", regulation.getStartTimeUTC());
        assertEquals(2, regulation.getGameType());
        assertEquals(GameState.FINAL, regulation.getGameState());
        assertEquals("BIF", regulation.getHomeTeam().getAbbrev());
        assertEquals(4, regulation.getHomeTeam().getScore());
        assertEquals("REG", regulation.getGameOutcome().getLastPeriodType());
        assertEquals("OT", games.get("testgame02").getGameOutcome().getLastPeriodType());
        assertEquals("SO", games.get("testgame03").getGameOutcome().getLastPeriodType());
        assertEquals(GameState.FUT, games.get("testgame04").getGameState());
        assertNull(games.get("testgame04").getHomeTeam().getScore(), "unplayed games say N/A");

        assertEquals(Set.of(ShlMapper.gameId("testgame02"), ShlMapper.gameId("testgame03")),
                ShlMapper.overtimeGameIds(new ArrayList<>(games.values())));
    }

    @Test
    void scheduleGameWithoutTeamsIsDropped() {
        ShlScheduleDto.Game game = new ShlScheduleDto.Game();
        game.setUuid("testgame09");
        game.setRawStartDateTime("2026-09-19T13:15:00.000Z");
        assertNull(ShlMapper.toGameDto(game));
    }

    @Test
    void playerLinesLeaveOutPlayersWhoNeverGotOnTheIce() {
        GameDto game = games().get("testgame01");
        Map<Long, ShlMapper.PlayerLine> lines = ShlMapper.playerLines(ShlFixtures.boxScore("testgame01"), game).stream()
                .collect(Collectors.toMap(ShlMapper.PlayerLine::playerId, Function.identity()));

        // 103 was dressed with TOI 00:00; 902 was the backup goalie and faced no shot
        assertEquals(Set.of(101L, 102L, 201L, 202L, 901L, 903L), lines.keySet());

        ShlMapper.PlayerLine center = lines.get(101L);
        assertEquals("Anton", center.firstName());
        assertEquals("Ek", center.lastName());
        assertEquals("C", center.positionCode());
        assertEquals("BIF", center.teamCode());
        assertEquals(game.getId(), center.gameLog().getGameId());
        assertEquals("2026-09-19", center.gameLog().getGameDate());
        assertEquals("FBK", center.gameLog().getOpponentAbbrev());
        assertEquals("H", center.gameLog().getHomeRoadFlag());
        assertEquals(2, center.gameLog().getGoals());
        assertEquals(1, center.gameLog().getAssists());
        assertEquals(3, center.gameLog().getPoints());
        assertEquals(2, center.gameLog().getPlusMinus());
        assertEquals(5, center.gameLog().getShots());
        assertEquals("18:12", center.gameLog().getToi());

        assertEquals("D", lines.get(102L).positionCode());
        assertEquals("R", lines.get(201L).positionCode());
        assertEquals("L", lines.get(202L).positionCode());
        assertEquals("R", lines.get(201L).gameLog().getHomeRoadFlag());
        assertEquals("BIF", lines.get(201L).gameLog().getOpponentAbbrev());

        ShlMapper.PlayerLine goalie = lines.get(901L);
        assertEquals("G", goalie.positionCode());
        assertEquals(0, goalie.gameLog().getPoints());
    }

    @Test
    void storedGameLogRoundTripsToTheWriterShape() {
        GameLog stored = new GameLog();
        stored.setGameId(7L);
        stored.setGameDate(LocalDate.parse("2026-10-01"));
        stored.setOpponentTeamCode("FBK");
        stored.setHomeGame(false);
        stored.setGoals(1);
        stored.setAssists(2);
        stored.setPoints(3);
        stored.setPlusMinus(-1);
        stored.setShots(4);
        stored.setTimeOnIce(965);

        var log = ShlMapper.fromStored(stored);

        assertEquals("2026-10-01", log.getGameDate());
        assertEquals("R", log.getHomeRoadFlag());
        assertEquals("16:05", log.getToi());
        assertEquals(3, log.getPoints());
    }

    @Test
    void teamsCountOvertimeWinsAsWinsAndUseThreePointsPerGame() {
        Set<Long> overtime = Set.of(2L, 3L);
        // Regulation win, overtime win, shootout loss, regulation loss: 3 + 2 + 1 + 0 points
        List<TeamGame> games = List.of(teamGame(1, true, false), teamGame(2, true, false),
                teamGame(3, false, true), teamGame(4, false, false));
        var row = ShlFixtures.standings().getFirst();

        Team team = ShlMapper.toTeam(row, ShlFixtures.SEASON_KEY, games, overtime);

        assertEquals("BIF", team.getTeamCode());
        assertEquals(ShlFixtures.SEASON_KEY, team.getSeasonId());
        assertEquals("Brynäs IF", team.getTeamName());
        assertEquals("https://example.test/logos/bif.svg", team.getLogoUrl());
        assertEquals(1, team.getWins());
        assertEquals(1, team.getOvertimeLosses());
        assertEquals(4, team.getPoints());
        assertEquals(1, team.getLeagueSequence());
        assertEquals(4.0 / 6, team.getPointPercentage(), 1e-9);
        assertEquals(6.0 / 4, team.getLast10GamesPPG(), 1e-9);
        assertEquals(6.0 / 12, team.getLast10GamesPointPercentage(), 1e-9);
        assertEquals(0, team.getCurrentWinStreak());
        assertEquals(2, team.getCurrentLossStreak());
    }

    @Test
    void winStreakCountsBackFromTheLatestGame() {
        Team team = new Team();
        ShlMapper.applyForm(team, List.of(teamGame(1, false, false), teamGame(2, true, false), teamGame(3, true, false)),
                Set.of());
        assertEquals(2, team.getCurrentWinStreak());
        assertEquals(0, team.getCurrentLossStreak());
        assertEquals(2.0, team.getLast10GamesPPG(), 1e-9);
        assertEquals(6.0 / 9, team.getLast10GamesPointPercentage(), 1e-9);
    }

    private static Map<String, GameDto> games() {
        return ShlFixtures.schedule().stream()
                .map(game -> Map.entry(game.getUuid(), ShlMapper.toGameDto(game)))
                .filter(entry -> Objects.nonNull(entry.getValue()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    private static TeamGame teamGame(long gameId, boolean won, boolean overtimeLoss) {
        TeamGame game = new TeamGame();
        game.setGameId(gameId);
        game.setWon(won);
        game.setOvertimeLoss(overtimeLoss);
        return game;
    }
}
