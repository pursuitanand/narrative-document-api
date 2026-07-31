package com.company.documents.entity.enums;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle state of a narrative document.
 *
 * <p>The enum owns its own transition rules rather than delegating them to a service, so that the
 * state machine cannot be bypassed by a new caller: every mutation path must go through
 * {@link #canTransitionTo(DocumentStatus)}.</p>
 *
 * <pre>
 *   DRAFT ──verify──&gt; VERIFIED ──delete──&gt; DELETED
 *     │                                       │
 *     └──────────────delete──────────────&gt;    │
 *                                             │
 *   DRAFT &lt;─────────restore─────────────────-─┘
 * </pre>
 *
 * <p>A {@link #VERIFIED} document is locked: it can only be deleted, never edited. Restoring a
 * deleted document always returns it to {@link #DRAFT} so that a previously verified document has
 * to be re-verified by a human before it counts as verified again.</p>
 */
@Schema(description = "Lifecycle state of a narrative document. DRAFT is the only editable state; VERIFIED is"
                    + " locked and can only be deleted; DELETED is a soft delete, excluded from searches but fully"
                    + " recoverable together with its history. Restoring always returns a document to DRAFT, so a"
                    + " human re-verifies rather than inheriting an attestation.")
public enum DocumentStatus {

    /** Editable working copy. The only state in which the payload may be modified. */
    DRAFT,

    /** Signed off by a verifier. Immutable payload. */
    VERIFIED,

    /** Soft deleted. Excluded from searches but fully recoverable, together with its history. */
    DELETED;

    /**
     * @return the states this state may legally move to; never {@code null}.
     */
    public Set<DocumentStatus> allowedTargets() {
        switch (this) {
            case DRAFT:
                return EnumSet.of(VERIFIED, DELETED);
            case VERIFIED:
                return EnumSet.of(DELETED);
            case DELETED:
                return EnumSet.of(DRAFT);
            default:
                return Collections.emptySet();
        }
    }

    /**
     * @param target candidate next state, may be {@code null}
     * @return {@code true} when moving from this state to {@code target} is allowed
     */
    public boolean canTransitionTo(DocumentStatus target) {
        return target != null && allowedTargets().contains(target);
    }

    /**
     * @return {@code true} when the document payload may still be modified in this state
     */
    public boolean isEditable() {
        return this == DRAFT;
    }
}
