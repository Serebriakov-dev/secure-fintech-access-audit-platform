package dev.serebriakov.fintech.audit.application.port.out;

public record AuditChainHead(long lastSequence, String lastHash) {
}
