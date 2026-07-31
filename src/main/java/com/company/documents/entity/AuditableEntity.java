package com.company.documents.entity;

import lombok.Getter;
import lombok.Setter;

import javax.persistence.Column;
import javax.persistence.MappedSuperclass;
import javax.persistence.PrePersist;
import javax.persistence.PreUpdate;
import javax.persistence.Version;
import java.time.LocalDateTime;

/**
 * Common provenance and concurrency columns for the service's mutable aggregates.
 *
 * <p>Timestamps are maintained by JPA lifecycle callbacks so no code path can forget them. The
 * <em>actor</em> fields are not: {@code createdBy} / {@code modifiedBy} are set explicitly by the
 * service layer from the resolved caller identity, because guessing an actor is worse than failing
 * loudly when one is missing.</p>
 *
 * <h2>Meaning of {@code version}</h2>
 * <p>This single field serves two purposes on purpose. To JPA it is the optimistic lock: a concurrent
 * update loses with an {@link javax.persistence.OptimisticLockException} instead of silently
 * overwriting. To the domain it is the document revision number recorded on every audit row, which is
 * why a plain lock counter is preferable to a hidden timestamp-based one &mdash; audit history and
 * concurrency control then agree by construction rather than by convention.</p>
 */
@MappedSuperclass
@Getter
@Setter
public abstract class AuditableEntity {

    /** Identity of the caller that created the row. Never inferred; always supplied. */
    @Column(name = "created_by", nullable = false, updatable = false, length = 64)
    private String createdBy;

    /** Instant the row was first persisted. */
    @Column(name = "created_date", nullable = false, updatable = false)
    private LocalDateTime createdDate;

    /** Identity of the caller that last modified the row; {@code null} until first modification. */
    @Column(name = "modified_by", length = 64)
    private String modifiedBy;

    /** Instant of the last modification; equal to {@link #createdDate} on insert. */
    @Column(name = "modified_date")
    private LocalDateTime modifiedDate;

    /** Optimistic lock and domain revision number. See the class comment. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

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

    /**
     * @return the revision number, or {@code 0} for an entity that has not been persisted yet
     */
    public long getRevision() {
        return version == null ? 0L : version;
    }
}
