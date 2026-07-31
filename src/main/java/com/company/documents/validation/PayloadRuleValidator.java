package com.company.documents.validation;

import com.company.documents.entity.json.ValidationRule;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Evaluates a document type's configured rules against a narrative payload.
 *
 * <h2>Semantics worth stating explicitly</h2>
 * <ul>
 *     <li><b>Only {@code REQUIRED} enforces presence.</b> Every other rule constrains a value <em>if there is
 *         one</em>. Without that split, adding a {@code MAX_LENGTH} rule to an optional field would silently make the
 *         field mandatory &mdash; a configuration change with an effect nobody asked for.</li>
 *     <li><b>Every rule is evaluated.</b> The first failure does not stop the pass, so an author is told everything
 *         that is wrong at once.</li>
 *     <li><b>A misconfigured rule fails closed.</b> A rule whose argument does not parse is reported as a failure
 *         rather than skipped. Skipping it would mean a typo in configuration silently disables a clinical
 *         constraint, which is the worse of the two outcomes by a wide margin.</li>
 * </ul>
 *
 * <p>Failure messages name the field path and the constraint, never the value that failed: these are logged, and a
 * narrative field's value is clinical content.</p>
 */
@Slf4j
@Component
public class PayloadRuleValidator {

    /**
     * Evaluates the rules that apply in the given mode.
     *
     * @param rules   configured rules; {@code null} or empty yields no failures
     * @param payload content to check, must not be {@code null}
     * @param mode    determines whether verify-only rules participate
     * @return every failure found, in rule order; empty when the payload satisfies all applicable rules
     */
    public List<ValidationFailure> evaluate(List<ValidationRule> rules, JsonNode payload, ValidationMode mode) {
        List<ValidationFailure> failures = new ArrayList<ValidationFailure>();
        if (rules == null || rules.isEmpty()) {
            return failures;
        }

        for (ValidationRule rule : rules) {
            if (rule.isVerifyOnly() && !mode.includesVerifyOnlyRules()) {
                continue;
            }
            evaluateRule(rule, payload, failures);
        }
        return failures;
    }

    private void evaluateRule(ValidationRule rule, JsonNode payload, List<ValidationFailure> failures) {
        JsonNode value = resolve(payload, rule.getFieldPath());
        boolean present = value != null && !value.isMissingNode() && !value.isNull();

        if (rule.getRuleType() == null) {
            failures.add(failure(rule, "rule is misconfigured: no rule type"));
            return;
        }

        switch (rule.getRuleType()) {
            case REQUIRED:
                if (!present || isBlankText(value)) {
                    failures.add(failure(rule, "is required"));
                }
                return;
            case MAX_LENGTH:
                if (present) {
                    checkLength(rule, value, failures, true);
                }
                return;
            case MIN_LENGTH:
                if (present) {
                    checkLength(rule, value, failures, false);
                }
                return;
            case PATTERN:
                if (present) {
                    checkPattern(rule, value, failures);
                }
                return;
            case MIN_VALUE:
                if (present) {
                    checkBound(rule, value, failures, true);
                }
                return;
            case MAX_VALUE:
                if (present) {
                    checkBound(rule, value, failures, false);
                }
                return;
            case ALLOWED_VALUES:
                if (present) {
                    checkAllowedValues(rule, value, failures);
                }
                return;
            default:
                failures.add(failure(rule, "rule type " + rule.getRuleType() + " is not supported"));
        }
    }

    private void checkLength(ValidationRule rule, JsonNode value, List<ValidationFailure> failures,
                             boolean maximum) {
        Integer limit = parseInt(rule);
        if (limit == null) {
            failures.add(failure(rule, "rule is misconfigured: length limit is not a number"));
            return;
        }
        int length = value.asText("").length();
        if (maximum && length > limit) {
            failures.add(failure(rule, "must not exceed " + limit + " characters"));
        } else if (!maximum && length < limit) {
            failures.add(failure(rule, "must be at least " + limit + " characters"));
        }
    }

    private void checkPattern(ValidationRule rule, JsonNode value, List<ValidationFailure> failures) {
        if (rule.getValue() == null) {
            failures.add(failure(rule, "rule is misconfigured: no pattern supplied"));
            return;
        }
        try {
            if (!Pattern.compile(rule.getValue()).matcher(value.asText("")).matches()) {
                failures.add(failure(rule, "does not match the required format"));
            }
        } catch (PatternSyntaxException e) {
            // Configuration written through the API is checked for this at write time, so reaching here means the
            // row was edited directly in the database.
            log.warn("Validation rule for {} holds an uncompilable pattern", rule.getFieldPath());
            failures.add(failure(rule, "rule is misconfigured: pattern does not compile"));
        }
    }

    private void checkBound(ValidationRule rule, JsonNode value, List<ValidationFailure> failures,
                            boolean minimum) {
        BigDecimal limit = parseDecimal(rule.getValue());
        if (limit == null) {
            failures.add(failure(rule, "rule is misconfigured: bound is not a number"));
            return;
        }
        BigDecimal actual = value.isNumber()
                ? value.decimalValue()
                : parseDecimal(value.asText(""));
        if (actual == null) {
            failures.add(failure(rule, "must be a number"));
            return;
        }
        if (minimum && actual.compareTo(limit) < 0) {
            failures.add(failure(rule, "must be at least " + limit.toPlainString()));
        } else if (!minimum && actual.compareTo(limit) > 0) {
            failures.add(failure(rule, "must not exceed " + limit.toPlainString()));
        }
    }

    private void checkAllowedValues(ValidationRule rule, JsonNode value, List<ValidationFailure> failures) {
        if (rule.getValue() == null || rule.getValue().trim().isEmpty()) {
            failures.add(failure(rule, "rule is misconfigured: no allowed values supplied"));
            return;
        }
        String actual = value.asText("");
        for (String option : rule.getValue().split(",")) {
            if (option.trim().equals(actual)) {
                return;
            }
        }
        // The permitted options are configuration, not patient data, so naming them is safe and far more useful
        // than "invalid value".
        failures.add(failure(rule, "must be one of: " + rule.getValue()));
    }

    /**
     * Resolves a JSON pointer against the payload.
     *
     * @param payload   content being validated
     * @param fieldPath configured pointer
     * @return the addressed node, or {@code null} when the path is unusable or addresses nothing
     */
    private JsonNode resolve(JsonNode payload, String fieldPath) {
        if (fieldPath == null || fieldPath.isEmpty()) {
            return null;
        }
        try {
            return payload.at(fieldPath);
        } catch (IllegalArgumentException e) {
            // Not a valid pointer. Coherence checking rejects this at write time; treat as absent here so a
            // REQUIRED rule reports a failure rather than the request dying with an unhelpful stack trace.
            log.warn("Validation rule holds an invalid JSON pointer: {}", fieldPath);
            return null;
        }
    }

    private boolean isBlankText(JsonNode value) {
        return value.isTextual() && value.asText().trim().isEmpty();
    }

    private Integer parseInt(ValidationRule rule) {
        BigDecimal parsed = parseDecimal(rule.getValue());
        return parsed == null ? null : Integer.valueOf(parsed.intValue());
    }

    private BigDecimal parseDecimal(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * @param rule   rule that failed
     * @param reason why it failed, phrased to follow the field path
     * @return a failure naming the field and the constraint, using the rule's configured message when it has one
     */
    private ValidationFailure failure(ValidationRule rule, String reason) {
        String message = rule.getMessage() != null && !rule.getMessage().trim().isEmpty()
                ? rule.getMessage()
                : rule.getFieldPath() + " " + reason;
        return new ValidationFailure(rule.getFieldPath(), message);
    }
}
