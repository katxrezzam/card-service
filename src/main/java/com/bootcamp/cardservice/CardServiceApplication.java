package com.bootcamp.cardservice;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/** Punto de entrada de card-service: tarjetas de credito y debito con consumos y pagos
 * idempotentes. Contrato OpenAPI generado en /v3/api-docs, explorable en /swagger-ui.html. */
@OpenAPIDefinition(info = @Info(
        title = "card-service",
        version = "v1",
        description = "Tarjetas de credito (consumos/pagos contra limite) y de debito "
                + "(Entrega 2: compras que debitan una cuenta bancaria real)."))
@SpringBootApplication
public class CardServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(CardServiceApplication.class, args);
    }
}
