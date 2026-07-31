package com.company.documents.util;

import com.company.documents.exception.JsonSerializationException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * JSON helpers for code that runs outside the Spring container.
 *
 * <p>JPA {@link javax.persistence.AttributeConverter}s are instantiated by Hibernate, not by Spring,
 * so they cannot have an {@link ObjectMapper} injected. This holder gives them the same mapper
 * configuration the web layer uses, defined once in {@link ObjectMapperFactory}.</p>
 *
 * <p>Application code that <em>can</em> inject an {@code ObjectMapper} should do so; this class exists
 * for the converter boundary and for hashing, not as a general-purpose service locator.</p>
 */
public final class JsonUtils {

    private static final ObjectMapper MAPPER = ObjectMapperFactory.create();

    private JsonUtils() {
        throw new AssertionError("No instances");
    }

    /**
     * @return the shared, immutably configured mapper; callers must not reconfigure it
     */
    public static ObjectMapper mapper() {
        return MAPPER;
    }

    /**
     * Serialises a value to JSON.
     *
     * @param value value to serialise, may be {@code null}
     * @return the JSON text, or {@code null} when {@code value} is {@code null}
     * @throws JsonSerializationException when the value cannot be serialised
     */
    public static String toJson(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new JsonSerializationException(
                    "Unable to serialise " + value.getClass().getSimpleName() + " to JSON", e);
        }
    }

    /**
     * Deserialises JSON into the given type.
     *
     * @param json JSON text, may be {@code null} or blank
     * @param type target type
     * @param <T>  target type
     * @return the deserialised value, or {@code null} when the input is absent
     * @throws JsonSerializationException when the text is not valid JSON for {@code type}
     */
    public static <T> T fromJson(String json, Class<T> type) {
        if (isBlank(json)) {
            return null;
        }
        try {
            return MAPPER.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new JsonSerializationException(
                    "Unable to read JSON as " + type.getSimpleName() + ": " + rootMessage(e), e);
        }
    }

    /**
     * Deserialises JSON into a generic type such as {@code List<ValidationRule>}.
     *
     * @param json JSON text, may be {@code null} or blank
     * @param type target type token
     * @param <T>  target type
     * @return the deserialised value, or {@code null} when the input is absent
     * @throws JsonSerializationException when the text is not valid JSON for {@code type}
     */
    public static <T> T fromJson(String json, TypeReference<T> type) {
        if (isBlank(json)) {
            return null;
        }
        try {
            return MAPPER.readValue(json, type);
        } catch (JsonProcessingException e) {
            throw new JsonSerializationException(
                    "Unable to read JSON as " + type.getType().getTypeName() + ": " + rootMessage(e), e);
        }
    }

    /**
     * Parses JSON into a tree, used where the shape is caller-defined (narrative payloads).
     *
     * @param json JSON text, may be {@code null} or blank
     * @return the parsed tree, or {@code null} when the input is absent
     * @throws JsonSerializationException when the text is not well-formed JSON
     */
    public static JsonNode readTree(String json) {
        if (isBlank(json)) {
            return null;
        }
        try {
            return MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            throw new JsonSerializationException("Payload is not well-formed JSON: " + rootMessage(e), e);
        }
    }

    /**
     * @param json text to check, may be {@code null}
     * @return {@code true} when the text is well-formed JSON
     */
    public static boolean isWellFormed(String json) {
        if (isBlank(json)) {
            return false;
        }
        try {
            MAPPER.readTree(json);
            return true;
        } catch (JsonProcessingException e) {
            return false;
        }
    }

    /**
     * Computes the SHA-256 of a payload, used to detect no-op updates and to fingerprint stored blobs
     * without having to compare or log their content.
     *
     * @param json payload text, may be {@code null}
     * @return lower-case hex digest, or {@code null} when the input is {@code null}
     */
    public static String sha256(String json) {
        if (json == null) {
            return null;
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(json.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is mandated by the JLS for every conforming JRE.
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static String rootMessage(JsonProcessingException e) {
        return e.getOriginalMessage() == null ? e.getClass().getSimpleName() : e.getOriginalMessage();
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
