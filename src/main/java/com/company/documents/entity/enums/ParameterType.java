package com.company.documents.entity.enums;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Logical type of a pre-fill input parameter.
 *
 * <p>The legacy XML carried raw Java primitive names ({@code int}, {@code long}, ...). Storing a
 * closed enum instead of a free-text type name means the metadata can be validated on write, and it
 * decouples the configuration from the JVM type system so a non-Java pre-fill provider can be added
 * later without a data migration.</p>
 */
@Schema(description = "Logical type of a pre-fill input parameter. A closed enum rather than a free-text Java"
                    + " type name, so metadata can be validated on write and a non-Java provider can be added"
                    + " later without a data migration.")
public enum ParameterType {

    STRING(String.class),
    INTEGER(Integer.class),
    LONG(Long.class),
    DECIMAL(BigDecimal.class),
    BOOLEAN(Boolean.class),
    DATE(LocalDate.class),
    DATETIME(LocalDateTime.class);

    private final Class<?> javaType;

    ParameterType(Class<?> javaType) {
        this.javaType = javaType;
    }

    /**
     * @return the JVM type a value of this parameter type is bound to
     */
    public Class<?> getJavaType() {
        return javaType;
    }

    /**
     * Resolves a legacy XML type name (for example {@code int}, {@code java.lang.String}) onto this
     * enum, so historic configuration can be imported.
     *
     * @param legacyName the {@code type} attribute value from the legacy XML, may be {@code null}
     * @return the matching type, or {@link #STRING} when the name is unknown or absent
     */
    public static ParameterType fromLegacyName(String legacyName) {
        if (legacyName == null || legacyName.trim().isEmpty()) {
            return STRING;
        }
        String simple = legacyName.substring(legacyName.lastIndexOf('.') + 1).trim();
        if ("int".equalsIgnoreCase(simple) || "Integer".equalsIgnoreCase(simple)) {
            return INTEGER;
        }
        if ("long".equalsIgnoreCase(simple) || "Long".equalsIgnoreCase(simple)) {
            return LONG;
        }
        if ("double".equalsIgnoreCase(simple) || "float".equalsIgnoreCase(simple)
                || "BigDecimal".equalsIgnoreCase(simple)) {
            return DECIMAL;
        }
        if ("boolean".equalsIgnoreCase(simple) || "Boolean".equalsIgnoreCase(simple)) {
            return BOOLEAN;
        }
        for (ParameterType candidate : values()) {
            if (candidate.name().equalsIgnoreCase(simple)) {
                return candidate;
            }
        }
        return STRING;
    }
}
