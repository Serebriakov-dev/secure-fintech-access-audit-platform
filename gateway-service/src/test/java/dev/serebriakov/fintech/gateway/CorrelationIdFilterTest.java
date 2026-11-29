package dev.serebriakov.fintech.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class CorrelationIdFilterTest {

    private final CorrelationIdFilter filter = new CorrelationIdFilter();

    @Test
    void preservesSafeIncomingCorrelationId() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/graphql")
                        .header(
                                CorrelationIdFilter.CORRELATION_ID_HEADER,
                                "browser-request-42"
                        )
        );
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, current -> {
            forwarded.set(current);
            return Mono.empty();
        }).block();

        assertThat(forwarded.get().getRequest().getHeaders().getFirst(
                CorrelationIdFilter.CORRELATION_ID_HEADER
        )).isEqualTo("browser-request-42");
        assertThat(exchange.getResponse().getHeaders().getFirst(
                CorrelationIdFilter.CORRELATION_ID_HEADER
        )).isEqualTo("browser-request-42");
    }

    @Test
    void replacesUnsafeCorrelationId() {
        ServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/graphql")
                        .header(
                                CorrelationIdFilter.CORRELATION_ID_HEADER,
                                "invalid value with spaces"
                        )
        );
        AtomicReference<ServerWebExchange> forwarded = new AtomicReference<>();

        filter.filter(exchange, current -> {
            forwarded.set(current);
            return Mono.empty();
        }).block();

        String generated = forwarded.get().getRequest().getHeaders()
                .getFirst(CorrelationIdFilter.CORRELATION_ID_HEADER);
        assertThat(generated)
                .isNotBlank()
                .doesNotContain(" ");
    }
}
