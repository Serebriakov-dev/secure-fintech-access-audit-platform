package dev.serebriakov.fintech.bff.client;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

final class DownstreamResponseHandlers {

    private DownstreamResponseHandlers() {
    }

    static void throwIfError(
            HttpRequest request,
            ClientHttpResponse response
    ) throws IOException {
        String body = StreamUtils.copyToString(
                response.getBody(),
                StandardCharsets.UTF_8
        );
        throw new DownstreamServiceException(response.getStatusCode(), body);
    }
}
