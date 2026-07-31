package com.company.documents.audit;

import com.company.documents.entity.NarrativeDocument;
import com.company.documents.entity.enums.AuditAction;
import lombok.Builder;
import lombok.Getter;
import lombok.ToString;

/**
 * Command describing one thing that happened to a document, handed to
 * {@link com.company.documents.service.AuditService} to be recorded.
 *
 * <h2>Why a command object</h2>
 * <p>The alternative is a six-argument {@code record(document, action, oldJson, newJson, actor, comments)}
 * method whose two adjacent {@code String} snapshots can be swapped at a call site without the compiler
 * noticing &mdash; and a silently reversed before/after pair is a corrupt audit trail that no test would
 * obviously catch. Named builder fields make that mistake visible at the call site.</p>
 *
 * <h2>Why it carries the document, not its scalars</h2>
 * <p>The revision, type and status recorded in history are read from the live document rather than passed
 * separately, so a caller cannot record a revision that disagrees with the row it just wrote. The document must
 * therefore be handed over <em>after</em> the change has been applied to it.</p>
 *
 * <p>{@link #toString()} covers the descriptive fields only: the snapshots are clinical content and this object
 * exists to be logged about.</p>
 */
@Getter
@Builder
@ToString(of = {"action", "actor", "comments"})
public class AuditEvent {

    /**
     * The document as it stands <em>after</em> the change, source of the recorded revision, type and status.
     */
    private final NarrativeDocument document;

    /** What happened. */
    private final AuditAction action;

    /** Content before the change; {@code null} for a creation. */
    private final String oldJson;

    /** Content after the change; {@code null} for a deletion. */
    private final String newJson;

    /** User that performed the action. */
    private final String actor;

    /** Optional caller-supplied reason. */
    private final String comments;
}
