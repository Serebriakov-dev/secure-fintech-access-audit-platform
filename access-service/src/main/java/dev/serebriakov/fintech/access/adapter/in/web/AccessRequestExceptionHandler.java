package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.PolicyServiceUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class AccessRequestExceptionHandler {

    @ExceptionHandler(PolicyServiceUnavailableException.class)
    ProblemDetail handlePolicyServiceUnavailable() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
        problem.setTitle("Policy service unavailable");
        problem.setDetail("The access request was not stored because no policy decision was available.");
        return problem;
    }
}
