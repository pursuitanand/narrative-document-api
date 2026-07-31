package com.company.documents.entity.json;

import com.company.documents.entity.enums.ValidationRuleType;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * One configured constraint on a narrative payload field, evaluated by
 * {@code ValidationService} when a document of the owning type is saved or verified.
 *
 * <p>Value object, persisted inside the {@code validation_rules_json} column of
 * {@link com.company.documents.entity.DocumentMetadata}.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "One configured constraint on a narrative payload field, evaluated when a document of the"
                    + " owning type is saved or verified.")
public class ValidationRule implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * Location of the constrained value inside the narrative payload, expressed as a JSON pointer
     * (for example {@code /sections/0/body}).
     */
    @NotBlank(message = "validation rule fieldPath is required")
    @Schema(description = "Location of the constrained value inside the narrative payload, as a JSON pointer",
            example = "/sections/0/body")
    private String fieldPath;

    /** Constraint to apply. */
    @NotNull(message = "validation rule type is required")
    @Schema(description = "Constraint to apply")
    private ValidationRuleType ruleType;

    /**
     * Constraint argument, interpreted according to {@link #ruleType}: a number for the length and
     * range rules, a regular expression for {@link ValidationRuleType#PATTERN}, a comma-separated
     * list for {@link ValidationRuleType#ALLOWED_VALUES}, and {@code null} for
     * {@link ValidationRuleType#REQUIRED}.
     */
    @Schema(description = "Constraint argument, interpreted according to `ruleType`: a number for the length and"
                        + " range rules, a regular expression for PATTERN, a comma-separated list for"
                        + " ALLOWED_VALUES, and omitted for REQUIRED.",
            example = "20000")
    private String value;

    /**
     * Message reported when the rule fails. Optional; a generated message is used when absent.
     * Must never contain narrative content, since validation failures are logged.
     */
    @Schema(description = "Message reported when the rule fails; a generated message is used when absent. Must"
                        + " never contain narrative content, since validation failures are logged.",
            example = "Narrative body exceeds the permitted length")
    private String message;

    /**
     * {@code true} when the rule is only enforced at verification time, allowing an incomplete draft
     * to be saved but not signed off.
     */
    @Builder.Default
    @Schema(description = "Enforce this rule only at verification time, so an incomplete draft can be saved but not"
                        + " signed off",
            defaultValue = "false")
    private boolean verifyOnly = false;
}
