package com.whoshothockey.datajob.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Settings for the SHL site API ({@code shl.api.*}).
 * <p>
 * The SHL has its own request budget, separate from the NHL one: one request at a time, at most
 * {@code requestsPerSecond} starts per second.
 *
 * @param baseUrl           API root, without a trailing slash
 * @param userAgent         User-Agent sent with every request
 * @param requestsPerSecond request starts per second
 * @param maxAttempts       attempts per request, the first included
 * @param operationDeadline total time one request may spend, waits and retries included
 */
@ConfigurationProperties("shl.api")
public record ShlApiProperties(
        @DefaultValue("https://www.shl.se/api") String baseUrl,
        @DefaultValue("WhosHotHockey/1.0 (stats site; one request per second)") String userAgent,
        @DefaultValue("1") double requestsPerSecond,
        @DefaultValue("3") int maxAttempts,
        @DefaultValue("120s") Duration operationDeadline) {

    /** The request policy for {@link com.whoshothockey.datajob.service.ApiClient}: one in flight, no bursts. */
    public ApiRequestProperties requestPolicy() {
        return new ApiRequestProperties(1, requestsPerSecond, 1, maxAttempts, Duration.ofSeconds(2),
                Duration.ofSeconds(60), operationDeadline, 5, Duration.ofSeconds(60));
    }
}
