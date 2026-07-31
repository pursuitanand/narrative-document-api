package com.company.documents.entity;

import com.company.documents.entity.enums.DocumentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.Id;
import javax.persistence.Table;
import java.time.LocalDateTime;

/**
 * Header of a narrative document: everything that is searched, secured or reported on.
 *
 * <h2>The payload is deliberately absent</h2>
 * <p>The authored JSON is <em>not</em> a column of this entity. It is written through
 * {@code DocumentStorageService} and referenced by {@link #storageTarget} plus {@link #storageRef}.
 * Two consequences make this worth the extra table:</p>
 * <ul>
 *     <li>a search or a status change never drags a multi-megabyte blob through the persistence
 *         context;</li>
 *     <li>replacing database storage with S3 or Azure Blob Storage changes one adapter, not this
 *         entity, its repository, the services above it or the controllers.</li>
 * </ul>
 *
 * <h2>Type reference</h2>
 * <p>{@link #documentType} is a plain column carrying a database foreign key to
 * {@code document_metadata.document_type}, not a {@code @ManyToOne}. Referential integrity is enforced
 * by the database, while reading a document never lazily loads its configuration &mdash; the service
 * layer fetches metadata explicitly, once, when it actually needs it.</p>
 */
@Entity
@Table(name = "narrative_document")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(of = {"id", "documentType", "status", "storageTarget"})
public class NarrativeDocument extends AuditableEntity {

    /**
     * Client-visible identifier, a UUID assigned by the service. Opaque and non-sequential so that
     * document identifiers cannot be enumerated and are safe to mint before the row exists.
     */
    @Id
    @Column(name = "id", length = 36, updatable = false)
    private String id;

    /** Configured type of this document; foreign key to {@code document_metadata.document_type}. */
    @Column(name = "document_type", nullable = false, updatable = false, length = 64)
    private String documentType;

    /** Subject of the narrative. Indexed: the primary search axis. */
    @Column(name = "patient_id", nullable = false, length = 64)
    private String patientId;

    /** Lifecycle state; governs whether the payload may still change. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    private DocumentStatus status;

    /**
     * Storage destination copied from the document type's metadata at creation time. Copied rather than
     * dereferenced so that re-pointing a document type's storage never orphans documents already
     * written to the previous destination.
     */
    @Column(name = "storage_target", nullable = false, length = 128)
    private String storageTarget;

    /** Handle returned by the storage adapter, meaningful only to that adapter. */
    @Column(name = "storage_ref", nullable = false, length = 200)
    private String storageRef;

    /**
     * Fingerprint of the stored payload. Lets an update detect that nothing actually changed &mdash;
     * and therefore skip writing a misleading audit row &mdash; without loading or logging content.
     */
    @Column(name = "content_hash", length = 64)
    private String contentHash;

    /** Caller that signed the document off; {@code null} until verified. */
    @Column(name = "verified_by", length = 64)
    private String verifiedBy;

    /** Instant of sign-off; {@code null} until verified. */
    @Column(name = "verified_date")
    private LocalDateTime verifiedDate;

    /**
     * @return {@code true} when the payload may still be modified
     */
    public boolean isEditable() {
        return status != null && status.isEditable();
    }

    /**
     * @return {@code true} when the document has been signed off and locked
     */
    public boolean isVerified() {
        return status == DocumentStatus.VERIFIED;
    }
}
