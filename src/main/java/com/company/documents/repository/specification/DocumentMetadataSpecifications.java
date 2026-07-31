package com.company.documents.repository.specification;

import com.company.documents.dto.metadata.DocumentMetadataSearchCriteria;
import com.company.documents.entity.DocumentMetadata;
import org.springframework.data.jpa.domain.Specification;

import javax.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.List;

/**
 * Criteria-API predicates for document-metadata filtering.
 *
 * <p>A specification rather than a family of derived query methods, for one reason: absent filters are
 * <em>omitted from the generated SQL</em>. The alternative &mdash; a JPQL query with
 * {@code (:category IS NULL OR category = :category)} per filter &mdash; produces a WHERE clause the
 * optimiser cannot use an index for, and grows combinatorially as filters are added.</p>
 */
public final class DocumentMetadataSpecifications {

    private DocumentMetadataSpecifications() {
        throw new AssertionError("No instances");
    }

    /**
     * Builds the combined predicate for a filter request.
     *
     * @param criteria validated filter, must not be {@code null}
     * @return a specification matching every supplied filter, combined with AND
     */
    public static Specification<DocumentMetadata> matching(final DocumentMetadataSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<Predicate>(4);

            if (!criteria.isIncludeInactive()) {
                predicates.add(cb.isTrue(root.<Boolean>get("active")));
            }

            if (hasText(criteria.getDocumentType())) {
                // Compared verbatim against the stored value. Document types are normalised to upper case
                // on write, so upper-casing the *filter* keeps the unique index usable; upper-casing the
                // column would not.
                predicates.add(cb.equal(root.get("documentType"),
                        criteria.getDocumentType().trim().toUpperCase()));
            }

            if (hasText(criteria.getCategory())) {
                // Category is free text stored as entered ("Family"), so a case-insensitive match has to
                // fold the column and forfeits the index. Acceptable here: this table holds tens of rows,
                // and a caller filtering "family" and getting nothing back would be a real defect.
                predicates.add(cb.equal(cb.upper(root.<String>get("category")),
                        criteria.getCategory().trim().toUpperCase()));
            }

            if (criteria.getTemplateType() != null) {
                predicates.add(cb.equal(root.get("templateType"), criteria.getTemplateType()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
