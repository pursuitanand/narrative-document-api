package com.company.documents.validation;

/**
 * One rejected field produced by a configured validation rule.
 *
 * <p>Immutable, and defined in the validation package rather than as a DTO: the exception layer must not
 * depend on an API response type, and the API layer maps this onto its own wire shape. That keeps a
 * reworded error contract from rippling into business code.</p>
 *
 * <p>Carries the field <em>path</em> and a reason, never the rejected value &mdash; these messages are
 * logged, and a narrative field's value is clinical content.</p>
 */
public final class ValidationFailure {

    private final String field;
    private final String message;

    /**
     * @param field   JSON pointer or property path of the rejected field
     * @param message why it was rejected
     */
    public ValidationFailure(String field, String message) {
        this.field = field;
        this.message = message;
    }

    /**
     * @return JSON pointer or property path of the rejected field
     */
    public String getField() {
        return field;
    }

    /**
     * @return why the field was rejected
     */
    public String getMessage() {
        return message;
    }

    @Override
    public String toString() {
        return field + ": " + message;
    }
}
