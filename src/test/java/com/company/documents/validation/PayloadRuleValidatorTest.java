package com.company.documents.validation;

import com.company.documents.entity.enums.ValidationRuleType;
import com.company.documents.entity.json.ValidationRule;
import com.company.documents.util.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Tests the configured-rule engine.
 *
 * <p>The behaviours pinned here are the ones that would be dangerous to get wrong quietly: that only
 * {@code REQUIRED} implies presence, that verify-only rules are skipped outside sign-off, and that a misconfigured rule
 * fails closed rather than being silently ignored.</p>
 */
class PayloadRuleValidatorTest {

    private PayloadRuleValidator validator;

    @BeforeEach
    void setUp() {
        validator = new PayloadRuleValidator();
    }

    private ValidationRule rule(String path, ValidationRuleType type, String value, boolean verifyOnly) {
        return ValidationRule.builder()
                .fieldPath(path)
                .ruleType(type)
                .value(value)
                .verifyOnly(verifyOnly)
                .build();
    }

    private JsonNode payload(String json) {
        return JsonUtils.readTree(json);
    }

    @Test
    @DisplayName("no rules configured means nothing to fail")
    void noRules() {
        assertThat(validator.evaluate(null, payload("{}"), ValidationMode.VERIFY)).isEmpty();
        assertThat(validator.evaluate(Collections.<ValidationRule>emptyList(), payload("{}"), ValidationMode.VERIFY))
                .isEmpty();
    }

    @Test
    @DisplayName("REQUIRED rejects an absent field, an empty string and a JSON null")
    void requiredRule() {
        List<ValidationRule> rules = Collections.singletonList(
                rule("/body", ValidationRuleType.REQUIRED, null, false));

        assertThat(validator.evaluate(rules, payload("{}"), ValidationMode.COMMIT)).hasSize(1);
        assertThat(validator.evaluate(rules, payload("{\"body\":\"\"}"), ValidationMode.COMMIT)).hasSize(1);
        assertThat(validator.evaluate(rules, payload("{\"body\":\"   \"}"), ValidationMode.COMMIT)).hasSize(1);
        assertThat(validator.evaluate(rules, payload("{\"body\":null}"), ValidationMode.COMMIT)).hasSize(1);
        assertThat(validator.evaluate(rules, payload("{\"body\":\"text\"}"), ValidationMode.COMMIT)).isEmpty();
    }

    @Test
    @DisplayName("a non-REQUIRED rule does not make an optional field mandatory")
    void onlyRequiredImpliesPresence() {
        List<ValidationRule> rules = Collections.singletonList(
                rule("/optional", ValidationRuleType.MAX_LENGTH, "10", false));

        assertThat(validator.evaluate(rules, payload("{}"), ValidationMode.COMMIT))
                .as("adding a length limit must not silently make the field required")
                .isEmpty();
    }

    @Test
    @DisplayName("verify-only rules are skipped on draft and commit, applied on verify")
    void verifyOnlyRules() {
        List<ValidationRule> rules = Collections.singletonList(
                rule("/body", ValidationRuleType.REQUIRED, null, true));
        JsonNode incomplete = payload("{}");

        assertThat(validator.evaluate(rules, incomplete, ValidationMode.DRAFT)).isEmpty();
        assertThat(validator.evaluate(rules, incomplete, ValidationMode.COMMIT)).isEmpty();
        assertThat(validator.evaluate(rules, incomplete, ValidationMode.VERIFY)).hasSize(1);
    }

    @Test
    @DisplayName("length bounds are enforced at the boundary")
    void lengthRules() {
        List<ValidationRule> max = Collections.singletonList(
                rule("/t", ValidationRuleType.MAX_LENGTH, "5", false));
        assertThat(validator.evaluate(max, payload("{\"t\":\"12345\"}"), ValidationMode.COMMIT)).isEmpty();
        assertThat(validator.evaluate(max, payload("{\"t\":\"123456\"}"), ValidationMode.COMMIT)).hasSize(1);

        List<ValidationRule> min = Collections.singletonList(
                rule("/t", ValidationRuleType.MIN_LENGTH, "3", false));
        assertThat(validator.evaluate(min, payload("{\"t\":\"abc\"}"), ValidationMode.COMMIT)).isEmpty();
        assertThat(validator.evaluate(min, payload("{\"t\":\"ab\"}"), ValidationMode.COMMIT)).hasSize(1);
    }

    @Test
    @DisplayName("numeric bounds accept both numbers and numeric strings")
    void valueRules() {
        List<ValidationRule> rules = Arrays.asList(
                rule("/n", ValidationRuleType.MIN_VALUE, "1", false),
                rule("/n", ValidationRuleType.MAX_VALUE, "10", false));

        assertThat(validator.evaluate(rules, payload("{\"n\":5}"), ValidationMode.COMMIT)).isEmpty();
        assertThat(validator.evaluate(rules, payload("{\"n\":\"5\"}"), ValidationMode.COMMIT)).isEmpty();
        assertThat(validator.evaluate(rules, payload("{\"n\":0}"), ValidationMode.COMMIT)).hasSize(1);
        assertThat(validator.evaluate(rules, payload("{\"n\":11}"), ValidationMode.COMMIT)).hasSize(1);
        assertThat(validator.evaluate(rules, payload("{\"n\":\"abc\"}"), ValidationMode.COMMIT))
                .as("a non-numeric value fails both bounds")
                .hasSize(2);
    }

    @Test
    @DisplayName("PATTERN must match the whole value")
    void patternRule() {
        List<ValidationRule> rules = Collections.singletonList(
                rule("/code", ValidationRuleType.PATTERN, "[A-Z]{3}", false));

        assertThat(validator.evaluate(rules, payload("{\"code\":\"ABC\"}"), ValidationMode.COMMIT)).isEmpty();
        assertThat(validator.evaluate(rules, payload("{\"code\":\"ABCD\"}"), ValidationMode.COMMIT))
                .as("a partial match must not pass")
                .hasSize(1);
    }

    @Test
    @DisplayName("ALLOWED_VALUES tolerates whitespace around the configured options")
    void allowedValuesRule() {
        List<ValidationRule> rules = Collections.singletonList(
                rule("/status", ValidationRuleType.ALLOWED_VALUES, "low, medium , high", false));

        assertThat(validator.evaluate(rules, payload("{\"status\":\"medium\"}"), ValidationMode.COMMIT)).isEmpty();
        assertThat(validator.evaluate(rules, payload("{\"status\":\"urgent\"}"), ValidationMode.COMMIT)).hasSize(1);
    }

    @Test
    @DisplayName("a misconfigured rule fails closed rather than being skipped")
    void misconfiguredRulesFailClosed() {
        assertThat(validator.evaluate(
                Collections.singletonList(rule("/t", ValidationRuleType.MAX_LENGTH, "not-a-number", false)),
                payload("{\"t\":\"x\"}"), ValidationMode.COMMIT))
                .as("a typo in configuration must not silently disable a constraint")
                .hasSize(1);

        assertThat(validator.evaluate(
                Collections.singletonList(rule("/t", ValidationRuleType.PATTERN, "[unclosed", false)),
                payload("{\"t\":\"x\"}"), ValidationMode.COMMIT))
                .hasSize(1);

        assertThat(validator.evaluate(
                Collections.singletonList(rule("/t", ValidationRuleType.ALLOWED_VALUES, "  ", false)),
                payload("{\"t\":\"x\"}"), ValidationMode.COMMIT))
                .hasSize(1);
    }

    @Test
    @DisplayName("a rule with no type is reported, not ignored")
    void missingRuleType() {
        assertThat(validator.evaluate(
                Collections.singletonList(rule("/t", null, null, false)),
                payload("{\"t\":\"x\"}"), ValidationMode.COMMIT))
                .hasSize(1);
    }

    @Test
    @DisplayName("every failing rule is reported, not just the first")
    void collectsAllFailures() {
        List<ValidationRule> rules = Arrays.asList(
                rule("/a", ValidationRuleType.REQUIRED, null, false),
                rule("/b", ValidationRuleType.REQUIRED, null, false),
                rule("/c", ValidationRuleType.REQUIRED, null, false));

        assertThat(validator.evaluate(rules, payload("{}"), ValidationMode.COMMIT)).hasSize(3);
    }

    @Test
    @DisplayName("a configured message replaces the generated one")
    void configuredMessageWins() {
        ValidationRule custom = ValidationRule.builder()
                .fieldPath("/body")
                .ruleType(ValidationRuleType.REQUIRED)
                .message("A narrative body is required before sign-off")
                .build();

        List<ValidationFailure> failures =
                validator.evaluate(Collections.singletonList(custom), payload("{}"), ValidationMode.VERIFY);

        assertThat(failures).hasSize(1);
        assertThat(failures.get(0).getMessage()).isEqualTo("A narrative body is required before sign-off");
        assertThat(failures.get(0).getField()).isEqualTo("/body");
    }

    @Test
    @DisplayName("nested pointers resolve through objects and arrays")
    void nestedPointer() {
        List<ValidationRule> rules = Collections.singletonList(
                rule("/sections/0/body", ValidationRuleType.REQUIRED, null, false));

        assertThat(validator.evaluate(rules,
                payload("{\"sections\":[{\"body\":\"text\"}]}"), ValidationMode.COMMIT)).isEmpty();
        assertThat(validator.evaluate(rules,
                payload("{\"sections\":[{\"body\":\"\"}]}"), ValidationMode.COMMIT)).hasSize(1);
        assertThat(validator.evaluate(rules,
                payload("{\"sections\":[]}"), ValidationMode.COMMIT)).hasSize(1);
    }
}
