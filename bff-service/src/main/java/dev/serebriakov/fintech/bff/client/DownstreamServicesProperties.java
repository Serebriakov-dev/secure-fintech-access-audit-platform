package dev.serebriakov.fintech.bff.client;

import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.time.Duration;

@Validated
@ConfigurationProperties("app.downstream")
public record DownstreamServicesProperties(
        @NotNull URI accessServiceUrl,
        @NotNull URI auditServiceUrl,
        @NotNull Duration connectTimeout,
        @NotNull Duration readTimeout
) {
}
