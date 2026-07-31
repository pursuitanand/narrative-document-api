package com.company.documents.dto.audit;

import com.company.documents.entity.enums.AuditAction;
import com.company.documents.entity.enums.DocumentStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * One entry in a document's history, as returned by the history listing.
 *
 * <p>The stored before/after snapshots are <em>not</em> included here. A history listing is a timeline:
 * who did what, when, and at which revision. Returning both snapshots per entry would make a fifty-entry
 * history a multi-megabyte response, and would broadcast clinical content to every caller that merely
 * wanted an activity log. Snapshots are fetched one revision at a time via
 * {@link DocumentVersionResponse}, or diffed via {@link DocumentVersionDiffResponse}.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "One entry in a document's history. Carries no content snapshot: a history listing is a"
                    + " timeline, and returning both snapshots per entry would make a fifty-entry history a"
                    + " multi-megabyte response. Fetch snapshots one revision at a time.")
public class DocumentAuditResponse {

    /** Identifier of the audit entry itself. */
    @Schema(description = "Identifier of the audit entry itself", example = "1042")
    private Long auditId;

    @Schema(example = "3f2c8b1e-9a44-4d6f-8b21-7c5e0d9a1f34")
    private String documentId;

    @Schema(example = "FAMILYPLANFRE")
    private String documentType;

    /** Revision of the document after this action; the address of the corresponding snapshot. */
    @Schema(description = "Revision after this action; the address of the corresponding snapshot", example = "3")
    private Long revision;

    /** What happened. */
    @Schema(description = "What happened")
    private AuditAction action;

    /** Lifecycle state after the action. */
    @Schema(description = "Lifecycle state after the action")
    private DocumentStatus status;

    /** Caller that performed the action. */
    @Schema(description = "Caller that performed the action", example = "jsmith")
    private String modifiedBy;

    private LocalDateTime modifiedDate;

    /** Caller-supplied reason, when one was given. */
    @Schema(description = "Caller-supplied reason, when one was given", example = "added body")
    private String comments;

    /**
     * Whether a content snapshot exists for this revision, so a client can decide whether offering
     * "view this version" makes sense without fetching it first.
     */
    @Schema(description = "Whether a content snapshot exists for this revision, so a client can decide whether"
                        + " offering \"view this version\" makes sense without fetching it first")
    private boolean contentAvailable;
}
