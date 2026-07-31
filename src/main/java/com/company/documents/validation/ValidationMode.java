package com.company.documents.validation;

/**
 * How strictly configured payload rules are applied to a given operation.
 *
 * <p>The same rule set is evaluated in every mode; what changes is whether rules whose
 * {@code verifyOnly} flag is set participate &mdash; see
 * {@link com.company.documents.entity.json.ValidationRule}. That flag
 * is what lets a document type demand a complete narrative at sign-off while still allowing an author to
 * save half of one and go to lunch.</p>
 */
public enum ValidationMode {

    /**
     * Interim save. Verify-only rules are skipped; structural rules still apply, because malformed content
     * must not reach storage even as a draft.
     */
    DRAFT,

    /**
     * Committed update. Verify-only rules are skipped, since the document is not being signed off yet, but
     * every other configured rule must pass.
     */
    COMMIT,

    /**
     * Sign-off. Every configured rule applies, including verify-only ones. This is the strictest mode and the
     * last point at which content can be rejected.
     */
    VERIFY;

    /**
     * @return {@code true} when rules marked verify-only participate in this mode
     */
    public boolean includesVerifyOnlyRules() {
        return this == VERIFY;
    }
}
