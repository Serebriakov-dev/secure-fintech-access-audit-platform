package dev.serebriakov.fintech.policy;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.grpc.server.port=0")
class PolicyServiceApplicationTests {

    @Test
    void contextLoads() {
    }
}
