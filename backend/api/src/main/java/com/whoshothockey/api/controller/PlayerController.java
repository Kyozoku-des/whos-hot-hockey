package com.whoshothockey.api.controller;

import com.whoshothockey.api.dto.MissedGameDto;
import com.whoshothockey.api.dto.PlayerDetailDto;
import com.whoshothockey.api.dto.PlayerGameLogDto;
import com.whoshothockey.api.dto.PlayerStandingsDto;
import com.whoshothockey.api.service.PlayerService;
import com.whoshothockey.domain.League;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.List;

/**
 * REST controller for player statistics endpoints.
 */
@RestController
@RequestMapping("/api/players")
@Tag(name = "Players", description = "Player statistics and standings")
@RequiredArgsConstructor
public class PlayerController {

    private final PlayerService playerService;

    // Regular-season points per game, oldest first. One-time snapshot of
    // https://api-web.nhle.com/v1/player/8447400/game-log/19851986/2
    private static final List<Integer> GRETZKY_1985_86 = readPoints("data/gretzky-1985-86.json");

    // A season that has ended never changes; a day keeps a correction from lingering.
    private static final CacheControl SNAPSHOT_CACHE = CacheControl.maxAge(Duration.ofDays(1)).cachePublic();

    private static List<Integer> readPoints(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            // List.of rejects nulls, so a malformed file fails at startup
            return List.of(JsonMapper.shared().readValue(in, Integer[].class));
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + path, e);
        }
    }

    @GetMapping("/gretzky-1985-86")
    @Operation(summary = "Wayne Gretzky's 1985-86 regular-season points per game, oldest first")
    public ResponseEntity<List<Integer>> getGretzkyPoints() {
        return ResponseEntity.ok().cacheControl(SNAPSHOT_CACHE).body(GRETZKY_1985_86);
    }

    @GetMapping("/{playerId}")
    @Operation(summary = "Get player detail",
               description = "Returns detailed information for a specific player")
    public ResponseEntity<PlayerDetailDto> getPlayerDetail(
            @PathVariable long playerId,
            @RequestParam(required = false, defaultValue = "NHL") League league,
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getPlayerDetail(league, playerId, season));
    }

    @GetMapping("/{playerId}/game-log")
    @Operation(summary = "Get player game log",
               description = "Returns the game-by-game log for a specific player in a season")
    public ResponseEntity<List<PlayerGameLogDto>> getPlayerGameLog(
            @PathVariable long playerId,
            @RequestParam(required = false, defaultValue = "NHL") League league,
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getPlayerGameLog(league, playerId, season));
    }

    @GetMapping("/{playerId}/missed-games")
    @Operation(summary = "Get player missed games",
               description = "Returns the games the player's current team played without them since "
                       + "their first game for it, oldest first")
    public ResponseEntity<List<MissedGameDto>> getPlayerMissedGames(
            @PathVariable long playerId,
            @RequestParam(required = false, defaultValue = "NHL") League league,
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getPlayerMissedGames(league, playerId, season));
    }

    @GetMapping("/standings")
    @Operation(summary = "Get player standings",
               description = "Returns all players for a season ordered by points descending")
    public ResponseEntity<List<PlayerStandingsDto>> getPlayerStandings(
            @RequestParam(required = false, defaultValue = "NHL") League league,
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getPlayerStandings(league, season));
    }

    @GetMapping("/point-streaks")
    @Operation(summary = "Get players with point streaks",
               description = "Returns players currently on a point streak")
    public ResponseEntity<List<PlayerStandingsDto>> getPlayerPointStreaks(
            @RequestParam(required = false, defaultValue = "NHL") League league,
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getPlayerStreaks(league, season));
    }

    @GetMapping("/hot")
    @Operation(summary = "Get hot players",
               description = "Returns players flagged as hot based on recent performance")
    public ResponseEntity<List<PlayerStandingsDto>> getHotPlayers(
            @RequestParam(required = false, defaultValue = "NHL") League league,
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getHotPlayers(league, season));
    }
}
