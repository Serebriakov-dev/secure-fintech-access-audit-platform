package dev.serebriakov.fintech.access.audit;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@EnableConfigurationProperties(AuditOutboxProperties.class)
class AuditOutboxConfiguration {

    @Bean
    @ConditionalOnMissingBean(Clock.class)
    Clock auditOutboxClock() {
        return Clock.systemUTC();
    }
}
