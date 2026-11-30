package dev.serebriakov.fintech.audit.adapter.in.web;

import dev.serebriakov.fintech.audit.application.AuditEventNotFoundException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class AuditExceptionHandler {

    @ExceptionHandler(AuditEventNotFoundException.class)
    ProblemDetail handleNotFound(AuditEventNotFoundException exception) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        problem.setTitle("Audit event not found");
        problem.setDetail(exception.getMessage());
        return problem;
    }

    @ExceptionHandler({
            IllegalArgumentException.class,
            ConstraintViolationException.class
    })
    ProblemDetail handleInvalidRequest(RuntimeException exception) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Invalid audit query");
        problem.setDetail(exception.getMessage());
        return problem;
    }
}
