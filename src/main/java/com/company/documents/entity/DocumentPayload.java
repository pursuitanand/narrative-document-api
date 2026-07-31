package com.company.documents.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.Id;
import javax.persistence.PrePersist;
import javax.persistence.PreUpdate;
import javax.persistence.Table;
import java.time.LocalDateTime;

/**
 * Physical narrative payload, owned exclusively by the database-backed implementation of
 * {@code DocumentStorageService}.
 *
 * <p>This entity is an <em>implementation detail of one storage adapter</em>, not part of the domain
 * model. Nothing outside {@code service.impl.DatabaseDocumentStorageService} may reference it. When an
 * object-store adapter replaces the database one, this table simply stops being written to; the domain
 * entities, repositories, services and controllers are untouched.</p>
 *
 * <p>{@link #toString()} is restricted to the metadata columns: the payload is clinical content and
 * must never reach a log through an accidental interpolation.</p>
 */
@Entity
@Table(name = "document_payload")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(of = {"storageRef", "documentId", "contentHash", "sizeBytes"})
public class DocumentPayload {

    /** Storage handle; the primary key of this adapter's addressing scheme. */
    @Id
    @Column(name = "storage_ref", length = 200, updatable = false)
    private String storageRef;

    /** Owning document, denormalised so orphaned payloads can be found and reclaimed. */
    @Column(name = "document_id", nullable = false, updatable = false, length = 36)
    private String documentId;

    /**
     * The authored narrative JSON.
     *
     * <p>Not annotated {@code @Lob} on purpose: Hibernate maps {@code @Lob String} onto a PostgreSQL
     * {@code oid} (large object) column, which does not interoperate with the {@code TEXT} column this
     * schema declares. A plain {@code String} binds through {@code setString} and works identically on
     * H2, PostgreSQL and SQL Server.</p>
     */
    @Column(name = "payload_json", nullable = false, columnDefinition = "text")
    private String payloadJson;

    /** SHA-256 of {@link #payloadJson}, for integrity checks and no-op detection. */
    @Column(name = "content_hash", nullable = false, length = 64)
    private String contentHash;

    /** Payload size in bytes, for capacity reporting without reading the payload. */
    @Column(name = "size_bytes", nullable = false)
    private Integer sizeBytes;

    @Column(name = "created_date", nullable = false, updatable = false)
    private LocalDateTime createdDate;

    @Column(name = "modified_date", nullable = false)
    private LocalDateTime modifiedDate;

    @PrePersist
    void onPersist() {
        LocalDateTime now = LocalDateTime.now();
        if (createdDate == null) {
            createdDate = now;
        }
        modifiedDate = now;
    }

    @PreUpdate
    void onUpdate() {
        modifiedDate = LocalDateTime.now();
    }
}
