package com.whoshothockey.datajob.service.shl;

import com.whoshothockey.datajob.config.ApiRequestProperties;
import com.whoshothockey.datajob.config.ShlApiProperties;
import com.whoshothockey.datajob.dto.shl.ShlBoxScoreDto;
import com.whoshothockey.datajob.dto.shl.ShlLayoutInfoDto;
import com.whoshothockey.datajob.dto.shl.ShlScheduleDto;
import com.whoshothockey.datajob.dto.shl.ShlStandingsDto;
import com.whoshothockey.datajob.exception.NonRetryableApiClientException;
import com.whoshothockey.datajob.service.ApiClient;
import com.whoshothockey.datajob.service.IngestionMetrics;
import com.whoshothockey.datajob.service.RequestThrottle;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.util.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Client for the public JSON API behind www.shl.se.
 * <p>
 * Has its own HTTP connection, {@link RequestThrottle} and {@link ApiClient}, so SHL requests
 * follow their own budget (one at a time, one per second by default) and never take a slot from
 * the NHL budget. Retries, backoff and {@code Retry-After} handling are those of {@link ApiClient}.
 */
@Slf4j
@Service
public class ShlApiService {

    /** Game uuids are ten lowercase alphanumerics; anything else is refused before a request. */
    private static final Pattern GAME_UUID = Pattern.compile("[a-z0-9]{10}");

    private final String baseUrl;
    private final CloseableHttpClient httpClient;
    private final ApiClient apiClient;

    @Autowired
    public ShlApiService(ShlApiProperties properties, RestClient.Builder restClientBuilder, IngestionMetrics metrics) {
        ApiRequestProperties policy = properties.requestPolicy();
        this.baseUrl = properties.baseUrl();
        this.httpClient = HttpClients.custom()
                .useSystemProperties()
                .disableAutomaticRetries()
                .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create()
                        .useSystemProperties()
                        .setMaxConnTotal(policy.maxInFlight())
                        .setMaxConnPerRoute(policy.maxInFlight())
                        .setDefaultConnectionConfig(ConnectionConfig.custom()
                                .setConnectTimeout(Timeout.ofSeconds(5))
                                .build())
                        .build())
                .build();
        HttpComponentsClientHttpRequestFactory requestFactory = new HttpComponentsClientHttpRequestFactory(httpClient);
        requestFactory.setConnectionRequestTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(20));
        RestClient restClient = restClientBuilder
                .requestFactory(requestFactory)
                .defaultHeader(HttpHeaders.USER_AGENT, properties.userAgent())
                .build();
        this.apiClient = new ApiClient(restClient, new RequestThrottle(policy), policy, metrics);
    }

    /** For tests: talks through the given client. */
    ShlApiService(String baseUrl, ApiClient apiClient) {
        this.baseUrl = baseUrl;
        this.httpClient = null;
        this.apiClient = apiClient;
    }

    /**
     * Every season, series and game type the site has statistics for.
     *
     * @return the season index
     */
    public List<ShlLayoutInfoDto.Ssgt> getSeasons() {
        List<ShlLayoutInfoDto> layout = apiClient.get(baseUrl + "/statistics-v2/layout-info",
                new ParameterizedTypeReference<>() {});
        if (layout.isEmpty() || layout.getFirst().getOriginalSeasonSeriesGameTypeTeams() == null) {
            throw new NonRetryableApiClientException("SHL layout-info has no season index");
        }
        return layout.getFirst().getOriginalSeasonSeriesGameTypeTeams();
    }

    /**
     * Every game of a season, series and game type, played or not.
     *
     * @param ssgt the season/series/game type
     * @return the games, in no guaranteed order
     */
    public List<ShlScheduleDto.Game> getSchedule(ShlLayoutInfoDto.Ssgt ssgt) {
        String url = baseUrl + "/sports-v2/game-schedule?seasonUuid=" + encode(ssgt.getSeason().getUuid())
                + "&seriesUuid=" + encode(ssgt.getSeries().getUuid())
                + "&gameTypeUuid=" + encode(ssgt.getGameType().getUuid())
                + "&gamePlace=all&played=all";
        ShlScheduleDto schedule = apiClient.get(url, new ParameterizedTypeReference<>() {});
        return schedule.getGameInfo() != null ? schedule.getGameInfo() : List.of();
    }

    /**
     * The league table of a season, series and game type.
     *
     * @param ssgtUuid the season/series/game type
     * @return standings rows in rank order
     */
    public List<ShlStandingsDto.Row> getStandings(String ssgtUuid) {
        ShlStandingsDto standings = apiClient.get(baseUrl + "/gameday/team-standings/" + encode(ssgtUuid),
                new ParameterizedTypeReference<>() {});
        return standings.getLeagueStandings() != null ? standings.getLeagueStandings() : List.of();
    }

    /**
     * Player lines of one game.
     *
     * @param gameUuid the game
     * @return its box score
     * @throws IllegalArgumentException for a malformed game uuid
     */
    public ShlBoxScoreDto getBoxScore(String gameUuid) {
        if (gameUuid == null || !GAME_UUID.matcher(gameUuid).matches()) {
            throw new IllegalArgumentException("invalid SHL game uuid '" + gameUuid + "'");
        }
        return apiClient.get(baseUrl + "/gameday/boxscore/" + gameUuid, new ParameterizedTypeReference<>() {});
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @PreDestroy
    void close() {
        if (httpClient == null) {
            return;
        }
        try {
            httpClient.close();
        } catch (IOException e) {
            log.warn("Failed to close the SHL HTTP client: {}", e.getMessage());
        }
    }
}
