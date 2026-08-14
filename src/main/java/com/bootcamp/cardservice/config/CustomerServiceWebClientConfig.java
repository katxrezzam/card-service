package com.bootcamp.cardservice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/** WebClient hacia customer-service, con base-url resuelta desde config-server. */
@Configuration
public class CustomerServiceWebClientConfig {

    /** Crea el WebClient con la base-url configurada. */
    @Bean
    public WebClient customerServiceWebClient(
            @Value("${customer-service.base-url}") String baseUrl) {
        return WebClient.builder().baseUrl(baseUrl).build();
    }
}
