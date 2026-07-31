package com.company.documents.util;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * Single definition of how this service reads and writes JSON.
 *
 * <p>Two consumers need an identically configured mapper and must not drift apart:</p>
 * <ul>
 *     <li>the Spring MVC message converter, wired in
 *         {@link com.company.documents.config.JacksonConfig};</li>
 *     <li>the JPA attribute converters, which run outside the Spring context and therefore cannot be
 *         injected &mdash; see {@link JsonUtils}.</li>
 * </ul>
 *
 * <p>Deserialisation is strict ({@code FAIL_ON_UNKNOWN_PROPERTIES}) so a misspelled configuration key
 * is rejected at the API boundary instead of being silently dropped and discovered months later as
 * missing behaviour.</p>
 */
public final class ObjectMapperFactory {

    private ObjectMapperFactory() {
        throw new AssertionError("No instances");
    }

    /**
     * @return a new, fully configured mapper; callers own the returned instance
     */
    public static ObjectMapper create() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        mapper.enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        mapper.enable(DeserializationFeature.READ_ENUMS_USING_TO_STRING);
        mapper.enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
        return mapper;
    }
}
