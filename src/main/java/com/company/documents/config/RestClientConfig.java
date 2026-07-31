package com.company.documents.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

/**
 * HTTP client used to reach pre-fill providers.
 *
 * <p>Both timeouts are set explicitly. A {@link RestTemplate} built without them waits indefinitely, so one
 * unresponsive provider would hold a request thread per document creation until the container ran out &mdash; turning
 * a degraded upstream dependency into an outage of this service. Bounded waits keep the failure local and
 * diagnosable.</p>
 *
 * <p>The client reuses the service-wide {@link ObjectMapper} so a provider response is parsed under exactly the same
 * rules as an inbound request body.</p>
 */
@Configuration
public class RestClientConfig {

    /**
     * @param builder     Boot's pre-configured builder
     * @param properties  gateway timeouts
     * @param objectMapper service-wide mapper
     * @return the client used by the pre-fill service
     */
    @Bean
    public RestTemplate preFillRestTemplate(RestTemplateBuilder builder,
                                            NdsProperties properties,
                                            ObjectMapper objectMapper) {
        return builder
                .setConnectTimeout(Duration.ofMillis(properties.getPrefill().getConnectTimeoutMillis()))
                .setReadTimeout(Duration.ofMillis(properties.getPrefill().getReadTimeoutMillis()))
                .messageConverters(new MappingJackson2HttpMessageConverter(objectMapper))
                .build();
    }
}
