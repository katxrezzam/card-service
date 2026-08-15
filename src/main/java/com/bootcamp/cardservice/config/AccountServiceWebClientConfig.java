package com.bootcamp.cardservice.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/** Cliente HTTP hacia account-service, para validar y (mas adelante) debitar la cuenta asociada
 * a una tarjeta de debito (D8, Fase III). */
@Configuration
public class AccountServiceWebClientConfig {

    @Bean
    public WebClient accountServiceWebClient(
            @Value("${account-service.base-url}") String baseUrl) {
        return WebClient.builder().baseUrl(baseUrl).build();
    }
}
