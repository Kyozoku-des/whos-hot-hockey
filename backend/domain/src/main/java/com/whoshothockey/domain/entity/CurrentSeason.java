package com.whoshothockey.domain.entity;

import com.whoshothockey.domain.League;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * A season known to the site. There is at most one active season per league.
 */
@Entity
@Table(name = "current_season")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CurrentSeason {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String seasonId; // Storage key, see League: "20242025" or "SHL-20242025"

    @Column
    private String seasonDisplayName; // Format: "2024-2025"

    @Column
    private Boolean isActive;

    @Column
    private LocalDateTime lastUpdated;

    @Column(nullable = false, length = 8)
    private String league = League.NHL.name();
}
