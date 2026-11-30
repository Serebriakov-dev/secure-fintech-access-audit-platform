package dev.serebriakov.fintech.bff.client;

import org.springframework.http.HttpStatusCode;

public class DownstreamServiceException extends RuntimeException {

    private final HttpStatusCode status;
    private final String responseBody;

    public DownstreamServiceException(
            HttpStatusCode status,
            String responseBody
    ) {
        super("Downstream service returned HTTP " + status.value());
        this.status = status;
        this.responseBody = responseBody;
    }

    public HttpStatusCode status() {
        return status;
    }

    public String responseBody() {
        return responseBody;
    }
}
