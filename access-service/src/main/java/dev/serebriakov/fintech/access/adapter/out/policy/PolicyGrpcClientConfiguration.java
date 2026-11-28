package dev.serebriakov.fintech.access.adapter.out.policy;

import dev.serebriakov.fintech.policy.contract.v1.PolicyDecisionServiceGrpc;
import org.springframework.context.annotation.Configuration;
import org.springframework.grpc.client.ImportGrpcClients;

@Configuration(proxyBeanMethods = false)
@ImportGrpcClients(
        target = "policy-service",
        types = PolicyDecisionServiceGrpc.PolicyDecisionServiceBlockingStub.class
)
public class PolicyGrpcClientConfiguration {
}
