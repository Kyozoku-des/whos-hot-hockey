package com.whoshothockey.domain.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Entity representing an NHL team.
 * Uses composite key (teamCode + seasonId) to support multiple seasons.
 */
@Entity
@Table(name = "teams")
@Data
@NoArgsConstructor
@AllArgsConstructor
@IdClass(Team.TeamKey.class)
public class Team {

    @Id
    private String teamCode; // Three-letter team code (e.g., TOR, BOS)

    @Id
    @Column(nullable = false)
    private String seasonId; // Season ID (e.g., "20252026")

    @Column(nullable = false)
    private String teamName; // Full team name

    @Column
    private String logoUrl; // URL to team logo image

    @Column
    private Integer gamesPlayed;

    @Column
    private Integer wins;

    @Column
    private Integer losses;

    @Column
    private Integer overtimeLosses;

    @Column
    private Integer points;

    @Column
    private Integer leagueSequence; // NHL rank including tiebreakers

    @Column
    private Double pointPercentage;

    @Column
    private Integer goalsFor;

    @Column
    private Integer goalsAgainst;

    @Column
    private String conferenceName;

    @Column
    private String divisionName;

    @Column
    private Integer currentWinStreak;

    @Column
    private Integer currentLossStreak;

    // Explicit names: Boot 4's snake-case strategy inserts "_" after digits (last10_games...),
    // which no longer matches the existing V1 column names.
    @Column(name = "last10games_point_percentage")
    private Double last10GamesPointPercentage; // Point percentage over last 10 games (points / (games * 2))

    @Column(name = "last10gamesppg")
    private Double last10GamesPPG; // Points per game over last 10 games

    @Column
    private LocalDateTime lastUpdated;

    /**
     * Goal differential, derived rather than stored.
     *
     * @return goals for minus goals against, or null until both are known
     */
    public Integer getGoalDifferential() {
        return goalsFor == null || goalsAgainst == null ? null : goalsFor - goalsAgainst;
    }

    /**
     * Composite key class for Team entity.
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TeamKey implements Serializable {
        private String teamCode;
        private String seasonId;
    }
}
