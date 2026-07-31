package com.company.documents.entity.enums;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Action recorded on an immutable {@code document_audit} row.
 *
 * <p>Audit rows are append-only; the action explains why a new version of a document came to exist.</p>
 */
@Schema(description = "Action recorded on an audit entry, explaining why a new revision of a document came to"
                    + " exist.")
public enum AuditAction {

    /** First version of a document was stored. */
    CREATE,

    /** Payload or header fields were modified while in {@link DocumentStatus#DRAFT}. */
    UPDATE,

    /** Document was signed off and locked. */
    VERIFY,

    /** Document was soft deleted. */
    DELETE,

    /** Soft deleted document was returned to {@link DocumentStatus#DRAFT}. */
    RESTORE
}
