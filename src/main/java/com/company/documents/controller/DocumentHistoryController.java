package com.company.documents.controller;

import com.company.documents.dto.audit.AuditHistoryCriteria;
import com.company.documents.dto.audit.DocumentAuditResponse;
import com.company.documents.dto.audit.DocumentVersionDiffResponse;
import com.company.documents.dto.audit.DocumentVersionResponse;
import com.company.documents.dto.common.PageResponse;
import com.company.documents.service.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.api.annotations.ParameterObject;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.validation.Valid;
import javax.validation.constraints.Min;

/**
 * Read-only history endpoints for one document.
 *
 * <h2>Separate from the document controller on purpose</h2>
 * <p>History is a different concern with a different lifetime: it is append-only, it outlives the deletion of the
 * document it describes, and it is read by auditors rather than by authors. Keeping it in its own controller keeps that
 * boundary visible and stops the authoring controller from growing into a catch-all.</p>
 *
 * <h2>Deleted documents keep their history</h2>
 * <p>Unlike {@code GET /api/documents/{id}}, these endpoints serve soft-deleted documents. Someone investigating why a
 * document disappeared needs exactly the record of its deletion, so hiding it would defeat the purpose of having an
 * audit trail. What is still refused is history for an identifier that was never a document &mdash; "no history" and "no
 * such document" are different answers and both are given honestly.</p>
 */
@Slf4j
@Validated
@RestController
@RequestMapping("/api/documents/{documentId}")
@Tag(name = "Document history",
     description = "Read-only audit trail of one document: who did what, when, and at which revision. Unlike"
                 + " `GET /api/documents/{id}`, these endpoints serve soft-deleted documents — someone investigating"
                 + " why a document disappeared needs exactly the record of its deletion.")
public class DocumentHistoryController {

    private static final String DOCUMENT_ID = "Document identifier; soft-deleted documents are served here";
    private static final String EXAMPLE_ID = "3f2c8b1e-9a44-4d6f-8b21-7c5e0d9a1f34";

    private final AuditService auditService;

    public DocumentHistoryController(AuditService auditService) {
        this.auditService = auditService;
    }

    /**
     * Returns a document's history, newest first.
     *
     * <p>{@code GET /api/documents/{documentId}/history?page=0&size=20}</p>
     *
     * <p>Entries are a timeline &mdash; who did what, when, at which revision &mdash; and carry no content snapshots.
     * Each reports {@code contentAvailable} so a client knows which revisions can be opened.</p>
     *
     * @param documentId document whose history is wanted
     * @param criteria   paging, bound from the query string and validated
     * @return one page of history
     */
    @Operation(operationId = "getDocumentHistory",
               summary = "Get a document's history, newest first",
               description = "Entries are a timeline and carry no content snapshots. Each reports"
                           + " `contentAvailable` so a client knows which revisions can be opened — fetch those"
                           + " one at a time from `/versions/{revision}`.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "One page of history."),
            @ApiResponse(responseCode = "404", description = "That identifier was never a document.",
                    content = @Content)
    })
    @GetMapping("/history")
    public PageResponse<DocumentAuditResponse> getHistory(
            @Parameter(description = DOCUMENT_ID, example = EXAMPLE_ID) @PathVariable String documentId,
            @Valid @ParameterObject @ModelAttribute AuditHistoryCriteria criteria) {
        return auditService.getHistory(documentId, criteria);
    }

    /**
     * Returns the content of one historical revision.
     *
     * <p>{@code GET /api/documents/{documentId}/versions/3}</p>
     *
     * @param documentId document whose snapshot is wanted
     * @param revision   revision to load; zero is the creation revision
     * @return the content as it stood at that revision
     */
    @Operation(operationId = "getDocumentVersion",
               summary = "Get the content of one historical revision",
               description = "Every audit entry stores a complete snapshot rather than a diff, so any revision is"
                           + " served from a single row — no replaying of a change chain.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The content as it stood at that revision."),
            @ApiResponse(responseCode = "404",
                    description = "No such document, or no snapshot exists at that revision.", content = @Content)
    })
    @GetMapping("/versions/{revision}")
    public DocumentVersionResponse getVersion(
            @Parameter(description = DOCUMENT_ID, example = EXAMPLE_ID) @PathVariable String documentId,
            @Parameter(description = "Revision to load; zero is the creation revision", example = "3")
            @PathVariable @Min(value = 0, message = "revision must not be negative") long revision) {
        return auditService.getVersion(documentId, revision);
    }

    /**
     * Compares two revisions field by field.
     *
     * <p>{@code GET /api/documents/{documentId}/diff?from=2&to=5}</p>
     *
     * <p>Differences are reported as JSON pointers at the deepest point that changed, using the same addressing scheme
     * as configured validation rules. The pair is normalised, so passing the revisions the wrong way round yields the
     * same comparison rather than an inverted one.</p>
     *
     * @param documentId document to compare
     * @param from       one revision
     * @param to         the other revision
     * @return the differences between the two revisions
     */
    @Operation(operationId = "compareDocumentVersions",
               summary = "Compare two revisions field by field",
               description = "Differences are reported as JSON pointers at the deepest point that changed, using the"
                           + " same addressing scheme as configured validation rules. The pair is normalised, so"
                           + " passing the revisions the wrong way round yields the same comparison rather than an"
                           + " inverted one.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The differences between the two revisions."),
            @ApiResponse(responseCode = "404",
                    description = "No such document, or no snapshot exists at one of the revisions.",
                    content = @Content)
    })
    @GetMapping("/diff")
    public DocumentVersionDiffResponse compare(
            @Parameter(description = DOCUMENT_ID, example = EXAMPLE_ID) @PathVariable String documentId,
            @Parameter(description = "One revision", example = "2")
            @RequestParam @Min(value = 0, message = "from must not be negative") long from,
            @Parameter(description = "The other revision", example = "5")
            @RequestParam @Min(value = 0, message = "to must not be negative") long to) {
        return auditService.compare(documentId, from, to);
    }
}
