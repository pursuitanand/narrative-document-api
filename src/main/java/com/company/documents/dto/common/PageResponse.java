package com.company.documents.dto.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Stable envelope for paged results.
 *
 * <p>Spring's {@link Page} is deliberately <em>not</em> serialised directly: its JSON shape is an
 * implementation detail of Spring Data (it has changed between versions, and Boot logs a warning when
 * it is used as a response body). Publishing our own envelope means an upgrade of Spring Data cannot
 * break a client contract.</p>
 *
 * @param <T> element type
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Envelope for paged results. Deliberately not Spring's own Page, whose JSON shape is an"
                    + " implementation detail that has changed between versions — an upgrade of Spring Data cannot"
                    + " break a client of this envelope.")
public class PageResponse<T> {

    /** Elements on the requested page; never {@code null}. */
    @Schema(description = "Elements on the requested page; never null")
    private List<T> content;

    /** Zero-based index of the returned page. */
    @Schema(description = "Zero-based index of the returned page", example = "0")
    private int page;

    /** Requested page size. */
    @Schema(description = "Requested page size", example = "20")
    private int size;

    /** Total number of matching elements across all pages. */
    @Schema(description = "Total number of matching elements across all pages", example = "137")
    private long totalElements;

    /** Total number of pages available. */
    @Schema(description = "Total number of pages available", example = "7")
    private int totalPages;

    /** {@code true} when this is the first page. */
    @Schema(description = "True when this is the first page")
    private boolean first;

    /** {@code true} when this is the last page. */
    @Schema(description = "True when this is the last page")
    private boolean last;

    /**
     * Converts a Spring Data page of entities into a response envelope of DTOs.
     *
     * <p>The mapping function is applied element-wise, so callers never have to expose the entity type
     * to reuse the paging metadata.</p>
     *
     * @param page   source page, must not be {@code null}
     * @param mapper entity-to-DTO conversion, must not be {@code null}
     * @param <E>    source element type
     * @param <D>    target element type
     * @return a populated envelope
     */
    public static <E, D> PageResponse<D> from(Page<E> page, Function<E, D> mapper) {
        List<D> content = new ArrayList<D>(page.getNumberOfElements());
        for (E element : page.getContent()) {
            content.add(mapper.apply(element));
        }
        return PageResponse.<D>builder()
                .content(content)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .first(page.isFirst())
                .last(page.isLast())
                .build();
    }
}
