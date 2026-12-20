package com.whoshothockey.api.service;

import com.whoshothockey.domain.League;
import com.whoshothockey.domain.entity.CurrentSeason;
import com.whoshothockey.domain.repository.CurrentSeasonRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SeasonResolverTest {

    private final CurrentSeasonRepository repository = mock(CurrentSeasonRepository.class);
    private final SeasonResolver resolver = new SeasonResolver(repository);

    @Test
    void requestedSeasonIsKeyedByLeague() {
        assertThat(resolver.resolve(League.NHL, "20242025")).isEqualTo("20242025");
        assertThat(resolver.resolve(League.SHL, "20242025")).isEqualTo("SHL-20242025");
        assertThat(resolver.resolve("20242025")).isEqualTo("20242025");
    }

    @Test
    void withoutSeasonEachLeagueGetsItsOwnActiveSeason() {
        when(repository.findByLeagueAndIsActiveTrue("NHL")).thenReturn(Optional.of(active("20262027")));
        when(repository.findByLeagueAndIsActiveTrue("SHL")).thenReturn(Optional.of(active("SHL-20262027")));

        assertThat(resolver.resolve(League.NHL, null)).isEqualTo("20262027");
        assertThat(resolver.resolve(League.SHL, " ")).isEqualTo("SHL-20262027");
    }

    @Test
    void leagueWithoutActiveSeasonResolvesToNothing() {
        when(repository.findByLeagueAndIsActiveTrue("SHL")).thenReturn(Optional.empty());

        assertThat(resolver.resolve(League.SHL, null)).isNull();
    }

    private static CurrentSeason active(String seasonKey) {
        CurrentSeason season = new CurrentSeason();
        season.setSeasonId(seasonKey);
        season.setIsActive(true);
        return season;
    }
}
