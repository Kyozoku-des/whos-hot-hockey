package com.whoshothockey.api.controller;

import com.whoshothockey.api.dto.MissedGameDto;
import com.whoshothockey.api.dto.PlayerDetailDto;
import com.whoshothockey.api.dto.PlayerGameLogDto;
import com.whoshothockey.api.dto.PlayerStandingsDto;
import com.whoshothockey.api.service.PlayerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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

    // Regular-season points, oldest first. One-time snapshot of
    // https://api-web.nhle.com/v1/player/8447400/game-log/19851986/2
    private static final List<Integer> GRETZKY_1985_86 = List.of(
            3, 2, 1, 2, 3, 1, 3, 5, 4, 0, 3, 3, 2, 4, 1, 1, 1, 2, 2, 2,
            1, 2, 4, 1, 1, 5, 5, 1, 2, 7, 4, 3, 1, 6, 3, 2, 3, 2, 2, 3,
            6, 3, 4, 3, 3, 2, 2, 4, 2, 0, 3, 4, 3, 3, 2, 1, 1, 7, 4, 2,
            2, 2, 6, 1, 4, 4, 2, 4, 0, 2, 5, 3, 1, 3, 4, 1, 3, 2, 3, 1
    );

    @GetMapping("/gretzky-1985-86")
    @Operation(summary = "Wayne Gretzky's 1985-86 regular-season points per game, oldest first")
    public ResponseEntity<List<Integer>> getGretzkyPoints() {
        return ResponseEntity.ok(GRETZKY_1985_86);
    }

    @GetMapping("/{playerId}")
    @Operation(summary = "Get player detail",
               description = "Returns detailed information for a specific player")
    public ResponseEntity<PlayerDetailDto> getPlayerDetail(
            @PathVariable long playerId,
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getPlayerDetail(playerId, season));
    }

    @GetMapping("/{playerId}/game-log")
    @Operation(summary = "Get player game log",
               description = "Returns the game-by-game log for a specific player in a season")
    public ResponseEntity<List<PlayerGameLogDto>> getPlayerGameLog(
            @PathVariable long playerId,
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getPlayerGameLog(playerId, season));
    }

    @GetMapping("/{playerId}/missed-games")
    @Operation(summary = "Get player missed games",
               description = "Returns the games the player's current team played without them since "
                       + "their first game for it, oldest first")
    public ResponseEntity<List<MissedGameDto>> getPlayerMissedGames(
            @PathVariable long playerId,
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getPlayerMissedGames(playerId, season));
    }

    @GetMapping("/standings")
    @Operation(summary = "Get player standings",
               description = "Returns all players for a season ordered by points descending")
    public ResponseEntity<List<PlayerStandingsDto>> getPlayerStandings(
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getPlayerStandings(season));
    }

    @GetMapping("/point-streaks")
    @Operation(summary = "Get players with point streaks",
               description = "Returns players currently on a point streak")
    public ResponseEntity<List<PlayerStandingsDto>> getPlayerPointStreaks(
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getPlayerStreaks(season));
    }

    @GetMapping("/hot")
    @Operation(summary = "Get hot players",
               description = "Returns players flagged as hot based on recent performance")
    public ResponseEntity<List<PlayerStandingsDto>> getHotPlayers(
            @RequestParam(required = false) String season) {
        return ResponseEntity.ok(playerService.getHotPlayers(season));
    }
}
