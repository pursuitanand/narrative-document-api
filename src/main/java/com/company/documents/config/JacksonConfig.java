package com.company.documents.config;

import com.company.documents.util.ObjectMapperFactory;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

/**
 * Publishes the service-wide {@link ObjectMapper} as the mapper Spring MVC uses.
 *
 * <p>Declaring the bean explicitly (instead of tuning Boot's auto-configured builder) guarantees that
 * the web layer and the JPA attribute converters share one identical configuration &mdash; a JSON
 * document read from the API therefore round-trips through the database unchanged.</p>
 */
@Configuration
public class JacksonConfig {

    /**
     * @return the primary mapper used for request and response serialisation
     */
    @Bean
    @Primary
    public ObjectMapper objectMapper() {
        return ObjectMapperFactory.create();
    }
}
