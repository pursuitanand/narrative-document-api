package com.company.documents.config;

import com.company.documents.entity.json.PreFillConfig;
import com.company.documents.util.JsonUtils;

import javax.persistence.AttributeConverter;
import javax.persistence.Converter;

/**
 * Maps {@link PreFillConfig} to and from the {@code prefill_json} text column.
 *
 * <p>Text rather than a vendor JSON type on purpose: the same DDL then runs unchanged on H2 (local),
 * PostgreSQL and SQL Server. The configuration is never queried by its inner fields, so nothing is
 * lost by not using {@code jsonb} &mdash; and if that changes, a PostgreSQL-only expression index over
 * this column can be added without touching Java code.</p>
 */
@Converter
public class PreFillConfigConverter implements AttributeConverter<PreFillConfig, String> {

    @Override
    public String convertToDatabaseColumn(PreFillConfig attribute) {
        return JsonUtils.toJson(attribute);
    }

    @Override
    public PreFillConfig convertToEntityAttribute(String dbData) {
        return JsonUtils.fromJson(dbData, PreFillConfig.class);
    }
}
