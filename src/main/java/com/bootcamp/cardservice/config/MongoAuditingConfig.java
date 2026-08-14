package com.bootcamp.cardservice.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.config.EnableReactiveMongoAuditing;

/** Habilita createdAt/updatedAt automaticos via Mongo reactive auditing. Separada de la clase
 * {@code @SpringBootApplication} porque mezclarlas rompe los tests {@code @WebFluxTest}. */
@Configuration
@EnableReactiveMongoAuditing
public class MongoAuditingConfig {
}
