package com.whoshothockey.api.service;

import com.whoshothockey.domain.League;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LeagueTest {

    @Test
    void nhlKeepsThePlainSeasonIdAndTheShlPrefixesIt() {
        assertThat(League.NHL.seasonKey("20262027")).isEqualTo("20262027");
        assertThat(League.SHL.seasonKey("20262027")).isEqualTo("SHL-20262027");
        assertThat(League.SHL.seasonKey("SHL-20262027")).isEqualTo("SHL-20262027");
        assertThat(League.SHL.seasonKey(null)).isNull();
    }

    @Test
    void storageKeysMapBackToLeagueAndSeason() {
        assertThat(League.of("SHL-20262027")).isEqualTo(League.SHL);
        assertThat(League.of("20262027")).isEqualTo(League.NHL);
        assertThat(League.of(null)).isEqualTo(League.NHL);
        assertThat(League.seasonId("SHL-20262027")).isEqualTo("20262027");
        assertThat(League.seasonId("20262027")).isEqualTo("20262027");
    }

    @Test
    void leagueRules() {
        assertThat(League.NHL.pointsForWin()).isEqualTo(2);
        assertThat(League.SHL.pointsForWin()).isEqualTo(3);
        assertThat(League.NHL.statsSyncName()).isEqualTo("stats");
        assertThat(League.SHL.statsSyncName()).isEqualTo("stats-shl");
        assertThat(League.SHL.code()).isEqualTo("shl");
    }

    @Test
    void gamePointsFollowEachLeaguesWinValue() {
        assertThat(League.SHL.gamePoints(true, false, false)).isEqualTo(3);
        assertThat(League.SHL.gamePoints(true, true, false)).isEqualTo(2);
        assertThat(League.SHL.gamePoints(false, true, true)).isEqualTo(1);
        assertThat(League.SHL.gamePoints(false, false, false)).isZero();
        assertThat(League.NHL.gamePoints(true, false, false)).isEqualTo(2);
        assertThat(League.NHL.gamePoints(true, true, false)).isEqualTo(2);
        assertThat(League.NHL.gamePoints(false, true, true)).isEqualTo(1);
    }

    @Test
    void requestCodesAreCaseInsensitive() {
        assertThat(League.fromCode("shl")).isEqualTo(League.SHL);
        assertThat(League.fromCode(" SHL ")).isEqualTo(League.SHL);
        assertThat(League.fromCode(null)).isEqualTo(League.NHL);
        assertThat(League.fromCode("")).isEqualTo(League.NHL);
        assertThatThrownBy(() -> League.fromCode("khl")).isInstanceOf(IllegalArgumentException.class);
    }
}
