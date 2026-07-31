package com.company.documents.entity.enums;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Kind of metadata-driven constraint applied to a narrative payload field.
 *
 * <p>Bean Validation covers the fixed API contract (DTO shape); these rules cover the part of the
 * contract that is <em>configured per document type</em> and therefore cannot be expressed with
 * annotations.</p>
 */
@Schema(description = "Kind of configured constraint on a payload field. Bean Validation covers the fixed DTO"
                    + " shape; these rules cover the part of the contract that is configured per document type and"
                    + " therefore cannot be expressed with annotations.")
public enum ValidationRuleType {

    /** Field must be present and non-empty. Rule value is ignored. */
    REQUIRED,

    /** Text length must not exceed the numeric rule value. */
    MAX_LENGTH,

    /** Text length must be at least the numeric rule value. */
    MIN_LENGTH,

    /** Text must match the regular expression held in the rule value. */
    PATTERN,

    /** Numeric value must be greater than or equal to the numeric rule value. */
    MIN_VALUE,

    /** Numeric value must be less than or equal to the numeric rule value. */
    MAX_VALUE,

    /** Value must be one of the comma-separated options held in the rule value. */
    ALLOWED_VALUES
}
