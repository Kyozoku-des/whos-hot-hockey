package com.whoshothockey.api.config;

import com.whoshothockey.domain.League;
import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/**
 * Binds the {@code league} request parameter case-insensitively ({@code nhl}, {@code shl}). An
 * unknown league fails conversion, which {@link GlobalExceptionHandler} answers with 400.
 */
@Component
public class LeagueConverter implements Converter<String, League> {

    @Override
    public League convert(String source) {
        return League.fromCode(source);
    }
}
