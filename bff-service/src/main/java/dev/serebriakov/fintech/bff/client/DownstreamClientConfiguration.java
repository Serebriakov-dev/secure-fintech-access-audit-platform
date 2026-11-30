package dev.serebriakov.fintech.bff.client;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.net.http.HttpClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(DownstreamServicesProperties.class)
public class DownstreamClientConfiguration {

    @Bean
    @Qualifier("accessServiceRestClient")
    RestClient accessServiceRestClient(
            RestClient.Builder builder,
            DownstreamServicesProperties properties
    ) {
        return create(builder, properties.accessServiceUrl(), properties);
    }

    @Bean
    @Qualifier("auditServiceRestClient")
    RestClient auditServiceRestClient(
            RestClient.Builder builder,
            DownstreamServicesProperties properties
    ) {
        return create(builder, properties.auditServiceUrl(), properties);
    }

    private static RestClient create(
            RestClient.Builder builder,
            URI baseUrl,
            DownstreamServicesProperties properties
    ) {
        JdkClientHttpRequestFactory requestFactory =
                new JdkClientHttpRequestFactory(
                        HttpClient.newBuilder()
                                .connectTimeout(properties.connectTimeout())
                                .build()
                );
        requestFactory.setReadTimeout(properties.readTimeout());
        return builder
                .baseUrl(baseUrl.toString())
                .requestFactory(requestFactory)
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
                .build();
    }
}
