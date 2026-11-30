package dev.serebriakov.fintech.access.adapter.in.web;

import dev.serebriakov.fintech.access.application.AccessApprovalConflictException;
import dev.serebriakov.fintech.access.application.AccessApprovalForbiddenException;
import dev.serebriakov.fintech.access.application.AccessAssignmentConflictException;
import dev.serebriakov.fintech.access.application.AccessAssignmentForbiddenException;
import dev.serebriakov.fintech.access.application.AccessAssignmentNotFoundException;
import dev.serebriakov.fintech.access.application.AccessRequestNotFoundException;
import dev.serebriakov.fintech.access.application.PolicyServiceUnavailableException;
import jakarta.validation.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class AccessRequestExceptionHandler {

    @ExceptionHandler(ConstraintViolationException.class)
    ProblemDetail handleConstraintViolation(ConstraintViolationException exception) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Invalid request parameter");
        problem.setDetail(exception.getMessage());
        return problem;
    }

    @ExceptionHandler(PolicyServiceUnavailableException.class)
    ProblemDetail handlePolicyServiceUnavailable() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE);
        problem.setTitle("Policy service unavailable");
        problem.setDetail("The access request was not stored because no policy decision was available.");
        return problem;
    }

    @ExceptionHandler(AccessRequestNotFoundException.class)
    ProblemDetail handleAccessRequestNotFound(AccessRequestNotFoundException exception) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        problem.setTitle("Access request not found");
        problem.setDetail(exception.getMessage());
        return problem;
    }

    @ExceptionHandler(AccessAssignmentNotFoundException.class)
    ProblemDetail handleAccessAssignmentNotFound(
            AccessAssignmentNotFoundException exception
    ) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        problem.setTitle("Access assignment not found");
        problem.setDetail(exception.getMessage());
        return problem;
    }

    @ExceptionHandler(AccessAssignmentConflictException.class)
    ProblemDetail handleAccessAssignmentConflict(
            AccessAssignmentConflictException exception
    ) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setTitle("Access assignment cannot be changed");
        problem.setDetail(exception.getMessage());
        return problem;
    }

    @ExceptionHandler(AccessAssignmentForbiddenException.class)
    ProblemDetail handleAccessAssignmentForbidden(
            AccessAssignmentForbiddenException exception
    ) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        problem.setTitle("Access assignment operation is forbidden");
        problem.setDetail(exception.getMessage());
        return problem;
    }

    @ExceptionHandler(AccessApprovalConflictException.class)
    ProblemDetail handleApprovalConflict(AccessApprovalConflictException exception) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setTitle("Approval cannot be recorded");
        problem.setDetail(exception.getMessage());
        return problem;
    }

    @ExceptionHandler(AccessApprovalForbiddenException.class)
    ProblemDetail handleApprovalForbidden(AccessApprovalForbiddenException exception) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        problem.setTitle("Approval role is not permitted");
        problem.setDetail(exception.getMessage());
        return problem;
    }
}
