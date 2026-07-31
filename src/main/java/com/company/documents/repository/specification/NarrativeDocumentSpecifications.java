package com.company.documents.repository.specification;

import com.company.documents.dto.narrative.NarrativeDocumentSearchCriteria;
import com.company.documents.entity.NarrativeDocument;
import com.company.documents.entity.enums.DocumentStatus;
import org.springframework.data.jpa.domain.Specification;

import javax.persistence.criteria.Predicate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Criteria-API predicates for narrative-document search.
 *
 * <p>Unlike the metadata table, this one grows without bound, so every predicate here is written to stay
 * index-friendly: values are compared verbatim against the stored column rather than folded with
 * {@code UPPER()}, because folding a column defeats
 * {@code ix_narrative_document_patient} and {@code ix_narrative_document_type}. Identifiers arriving from
 * the API are normalised on the way in, not on the way out.</p>
 */
public final class NarrativeDocumentSpecifications {

    private NarrativeDocumentSpecifications() {
        throw new AssertionError("No instances");
    }

    /**
     * Builds the combined predicate for a search request.
     *
     * <p>Soft-deleted documents are excluded unless the caller explicitly asks for
     * {@link DocumentStatus#DELETED}. That default lives here rather than in the service so no query path
     * can bypass it.</p>
     *
     * @param criteria validated search criteria, must not be {@code null}
     * @return a specification matching every supplied filter, combined with AND
     */
    public static Specification<NarrativeDocument> matching(final NarrativeDocumentSearchCriteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<Predicate>(6);

            if (hasText(criteria.getPatientId())) {
                predicates.add(cb.equal(root.get("patientId"), criteria.getPatientId().trim()));
            }

            if (hasText(criteria.getDocumentType())) {
                predicates.add(cb.equal(root.get("documentType"),
                        criteria.getDocumentType().trim().toUpperCase()));
            }

            if (criteria.getStatus() != null) {
                predicates.add(cb.equal(root.get("status"), criteria.getStatus()));
            } else {
                // Deleted documents never surface in a routine search; asking for them has to be explicit.
                predicates.add(cb.notEqual(root.get("status"), DocumentStatus.DELETED));
            }

            if (hasText(criteria.getCreatedBy())) {
                predicates.add(cb.equal(root.get("createdBy"), criteria.getCreatedBy().trim()));
            }

            if (criteria.getCreatedFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.<LocalDateTime>get("createdDate"),
                        criteria.getCreatedFrom().atStartOfDay()));
            }

            if (criteria.getCreatedTo() != null) {
                // Half-open upper bound: the criteria carries a date, the column a timestamp, so an
                // inclusive "<= createdTo" would silently drop everything authored later that same day.
                predicates.add(cb.lessThan(root.<LocalDateTime>get("createdDate"),
                        criteria.getCreatedTo().plusDays(1).atStartOfDay()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}
