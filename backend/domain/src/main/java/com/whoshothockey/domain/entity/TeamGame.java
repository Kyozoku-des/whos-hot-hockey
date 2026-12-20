package com.whoshothockey.domain.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Entity representing a team's game result.
 * Used for calculating win/loss streaks.
 */
@Entity
@Table(name = "team_games", uniqueConstraints = {
        @UniqueConstraint(columnNames = {"teamCode", "gameId"})
})
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TeamGame {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long gameId;

    @Column(nullable = false)
    private String teamCode;

    @Column(nullable = false)
    private LocalDate gameDate; // Local game date

    @Column
    private String opponentTeamCode;

    @Column
    private Boolean homeGame;

    @Column
    private Integer goalsFor;

    @Column
    private Integer goalsAgainst;

    @Column
    private Boolean won;

    @Column
    private Boolean overtimeLoss;

    @Column
    private Boolean overtime; // Decided in overtime or a shootout; null for rows not synced since V12

    @Column
    private String gameType; // Regular season or playoffs

    @Column
    private String seasonId; // NHL season identifier (e.g., "20252026")

    @Column
    private Integer gameNumber; // Game number in the season (1-82)
}
