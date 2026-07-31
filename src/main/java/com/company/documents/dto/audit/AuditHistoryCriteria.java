package com.company.documents.dto.audit;

import com.company.documents.dto.common.PagedCriteria;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Paging parameters for a document's history listing.
 *
 * <p>Carries no filters. History is always read for one document, whose identifier is part of the URL, and it is
 * always ordered newest first &mdash; there is nothing left to choose. The type exists rather than passing a raw
 * page and size so the shared cap on page size in {@link PagedCriteria} applies here too: a document edited a
 * thousand times must not be able to return a thousand entries in one response.</p>
 */
@Getter
@Setter
@ToString
@EqualsAndHashCode(callSuper = true)
@Schema(description = "Paging for a document's history. No filters: history is always read for one document, whose"
                    + " identifier is in the URL, and always ordered newest first.")
public class AuditHistoryCriteria extends PagedCriteria {
}
