package dev.serebriakov.fintech.bff.web;

import dev.serebriakov.fintech.bff.client.DownstreamServiceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.ResourceAccessException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestControllerAdvice
public class BffExceptionHandler {

    private final ObjectMapper objectMapper;

    public BffExceptionHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @ExceptionHandler(DownstreamServiceException.class)
    ResponseEntity<Object> downstream(DownstreamServiceException exception) {
        Object body = parseBody(exception.responseBody());
        return ResponseEntity.status(exception.status()).body(body);
    }

    @ExceptionHandler(ResourceAccessException.class)
    ProblemDetail unavailable(ResourceAccessException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.SERVICE_UNAVAILABLE,
                "A required platform service is temporarily unavailable"
        );
        problem.setTitle("Downstream service unavailable");
        return problem;
    }

    private Object parseBody(String body) {
        if (body == null || body.isBlank()) {
            return ProblemDetail.forStatusAndDetail(
                    HttpStatus.BAD_GATEWAY,
                    "The downstream service returned no error details"
            );
        }
        try {
            JsonNode json = objectMapper.readTree(body);
            return json;
        } catch (JacksonException ignored) {
            return ProblemDetail.forStatusAndDetail(
                    HttpStatus.BAD_GATEWAY,
                    body
            );
        }
    }
}
