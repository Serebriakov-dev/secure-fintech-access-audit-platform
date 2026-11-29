package dev.serebriakov.fintech.bff.security;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.session.data.redis.config.annotation.web.http.EnableRedisHttpSession;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(
        name = "app.session.redis-enabled",
        havingValue = "true"
)
@EnableRedisHttpSession
public class RedisSessionConfiguration {
}
