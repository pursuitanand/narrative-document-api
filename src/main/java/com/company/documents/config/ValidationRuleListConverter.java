package com.company.documents.config;

import com.company.documents.entity.json.ValidationRule;
import com.company.documents.util.JsonUtils;
import com.fasterxml.jackson.core.type.TypeReference;

import javax.persistence.AttributeConverter;
import javax.persistence.Converter;
import java.util.ArrayList;
import java.util.List;

/**
 * Maps the configured {@link ValidationRule} list to and from the {@code validation_rules_json} column.
 *
 * <p>An absent or empty list is stored as {@code NULL} rather than {@code "[]"} so that "no rules
 * configured" has exactly one representation in the database, and always reads back as an empty
 * mutable list rather than {@code null}.</p>
 */
@Converter
public class ValidationRuleListConverter implements AttributeConverter<List<ValidationRule>, String> {

    private static final TypeReference<List<ValidationRule>> RULE_LIST =
            new TypeReference<List<ValidationRule>>() { };

    @Override
    public String convertToDatabaseColumn(List<ValidationRule> attribute) {
        if (attribute == null || attribute.isEmpty()) {
            return null;
        }
        return JsonUtils.toJson(attribute);
    }

    @Override
    public List<ValidationRule> convertToEntityAttribute(String dbData) {
        List<ValidationRule> rules = JsonUtils.fromJson(dbData, RULE_LIST);
        return rules == null ? new ArrayList<ValidationRule>() : rules;
    }
}
