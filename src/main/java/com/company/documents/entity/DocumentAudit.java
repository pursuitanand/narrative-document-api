package com.company.documents.entity;

import com.company.documents.entity.enums.AuditAction;
import com.company.documents.entity.enums.DocumentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.Table;
import java.time.LocalDateTime;

/**
 * One immutable entry in a document's history.
 *
 * <h2>Append-only by construction</h2>
 * <p>The entity exposes getters but no setters and is built through its {@link Builder}. There is no
 * update path and no repository method that modifies a row, so "never overwrite history" is enforced by
 * the type rather than by reviewer vigilance. Every state-changing operation on a narrative document
 * writes exactly one row here, in the same transaction as the change itself: if the audit row cannot be
 * written, the change is rolled back.</p>
 *
 * <h2>Before and after snapshots</h2>
 * <p>{@link #oldJson} and {@link #newJson} hold complete payload snapshots rather than a diff. Storage
 * is cheap; reconstructing a version from a chain of diffs whose middle entry is corrupt is not. The
 * history API can diff any two versions on read, and a full snapshot lets any historical version be
 * restored directly.</p>
 */
@Entity
@Table(name = "document_audit")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(of = {"auditId", "documentId", "revision", "action", "modifiedBy", "modifiedDate"})
public class DocumentAudit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "audit_id")
    private Long auditId;

    /** Document this entry belongs to. */
    @Column(name = "document_id", nullable = false, updatable = false, length = 36)
    private String documentId;

    /** Type of the document, denormalised so history can be reported on per type. */
    @Column(name = "document_type", nullable = false, updatable = false, length = 64)
    private String documentType;

    /**
     * Revision of the document <em>after</em> the recorded action, matching
     * {@link AuditableEntity#getRevision()}. Together with {@link #documentId} this is the address of a
     * historical version.
     */
    @Column(name = "revision", nullable = false, updatable = false)
    private Long revision;

    /** What happened. */
    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, updatable = false, length = 16)
    private AuditAction action;

    /** Lifecycle state after the action, so a status timeline needs no payload parsing. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, updatable = false, length = 32)
    private DocumentStatus status;

    /** Caller that performed the action. */
    @Column(name = "modified_by", nullable = false, updatable = false, length = 64)
    private String modifiedBy;

    /** Instant the action was recorded; set on persist and never changed. */
    @Column(name = "modified_date", nullable = false, updatable = false)
    private LocalDateTime modifiedDate;

    /**
     * Payload before the action; {@code null} for {@link AuditAction#CREATE}.
     *
     * <p>Plain {@code String}, not {@code @Lob}: see the note on
     * {@link DocumentPayload#getPayloadJson()}.</p>
     */
    @Column(name = "old_json", updatable = false, columnDefinition = "text")
    private String oldJson;

    /** Payload after the action; {@code null} for {@link AuditAction#DELETE}. */
    @Column(name = "new_json", updatable = false, columnDefinition = "text")
    private String newJson;

    /** Optional caller-supplied reason, for example the note accompanying a verification. */
    @Column(name = "comments", updatable = false, length = 500)
    private String comments;

    @PrePersist
    void onPersist() {
        if (modifiedDate == null) {
            modifiedDate = LocalDateTime.now();
        }
    }
}
