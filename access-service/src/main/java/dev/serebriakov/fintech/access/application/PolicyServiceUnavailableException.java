package dev.serebriakov.fintech.access.application;

public class PolicyServiceUnavailableException extends RuntimeException {

    public PolicyServiceUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
