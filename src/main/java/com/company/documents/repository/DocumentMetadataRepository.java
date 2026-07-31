package com.company.documents.repository;

import com.company.documents.entity.DocumentMetadata;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.Optional;

/**
 * Persistence gateway for document-type configuration.
 *
 * <p>Derived queries only &mdash; no native SQL and no JPQL string. Every lookup here is either by the
 * business key or an existence check, so method naming carries the whole query and there is nothing to
 * keep in step with the entity by hand. Multi-criteria filtering is expressed as a
 * {@link org.springframework.data.jpa.domain.Specification} instead of a growing family of
 * {@code findByAAndBAndC} methods; see
 * {@link com.company.documents.repository.specification.DocumentMetadataSpecifications}.</p>
 */
@Repository
public interface DocumentMetadataRepository
        extends JpaRepository<DocumentMetadata, Long>, JpaSpecificationExecutor<DocumentMetadata> {

    /**
     * Looks up a configuration by business key, whether active or retired.
     *
     * <p>Retired rows are included on purpose: historical documents reference their type by name, so
     * rendering an old document must still be able to resolve a withdrawn configuration.</p>
     *
     * @param documentType business key, expected already normalised to upper case
     * @return the configuration, or empty when no such type was ever registered
     */
    Optional<DocumentMetadata> findByDocumentType(String documentType);

    /**
     * Looks up a configuration that is currently available for authoring.
     *
     * @param documentType business key, expected already normalised to upper case
     * @return the active configuration, or empty when it is unknown or retired
     */
    Optional<DocumentMetadata> findByDocumentTypeAndActiveTrue(String documentType);

    /**
     * Duplicate-key check used before registering a new document type.
     *
     * <p>Spans active <em>and</em> retired rows, matching the unique constraint in the schema: a retired
     * type name must never be reused for a different configuration, because documents already reference
     * it. The correct response to "this type exists but is retired" is to restore it.</p>
     *
     * @param documentType business key, expected already normalised to upper case
     * @return {@code true} when the key is already taken
     */
    boolean existsByDocumentType(String documentType);
}
