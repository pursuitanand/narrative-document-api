package com.company.documents.dto.common;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;

/**
 * Paging parameters shared by the query endpoints, bound from the query string.
 *
 * <p>{@link #size} is capped rather than merely defaulted: an unbounded page size is a denial-of-service
 * vector against a table holding clinical documents, and a cap enforced by Bean Validation cannot be
 * forgotten by a future endpoint that reuses this type.</p>
 *
 * <p>Sort order is deliberately <em>not</em> a request parameter. Accepting a client-supplied property
 * name means either passing an unvalidated string into a Spring Data {@code Sort} &mdash; which reaches
 * the SQL layer &mdash; or maintaining a whitelist that must be kept in step with the entity. Each
 * endpoint declares its own sensible, indexed order instead.</p>
 */
@Getter
@Setter
public abstract class PagedCriteria {

    /** Zero-based page index. */
    @Min(value = 0, message = "page must not be negative")
    @Schema(description = "Zero-based page index", defaultValue = "0", example = "0")
    private int page = 0;

    /** Elements per page. */
    @Min(value = 1, message = "size must be at least 1")
    @Max(value = 200, message = "size must not exceed 200")
    @Schema(description = "Elements per page. Capped rather than merely defaulted: an unbounded page size is a"
                        + " denial-of-service vector against a table of clinical documents. Sort order is not a"
                        + " parameter — each endpoint declares its own.",
            defaultValue = "20", example = "20")
    private int size = 20;

    /**
     * Builds the Spring Data request for this criteria.
     *
     * @param sort order applied by the calling endpoint, must not be {@code null}
     * @return a page request honouring the validated paging parameters
     */
    public Pageable toPageable(Sort sort) {
        return PageRequest.of(page, size, sort);
    }
}
