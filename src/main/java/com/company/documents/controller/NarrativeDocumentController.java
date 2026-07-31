package com.company.documents.controller;

import com.company.documents.dto.common.PageResponse;
import com.company.documents.dto.narrative.CreateNarrativeDocumentRequest;
import com.company.documents.dto.narrative.NarrativeDocumentResponse;
import com.company.documents.dto.narrative.NarrativeDocumentSearchCriteria;
import com.company.documents.dto.narrative.NarrativeDocumentSummary;
import com.company.documents.dto.narrative.RestoreDocumentRequest;
import com.company.documents.dto.narrative.SaveDraftRequest;
import com.company.documents.dto.narrative.UpdateNarrativeDocumentRequest;
import com.company.documents.dto.narrative.VerifyDocumentRequest;
import com.company.documents.service.CurrentUserProvider;
import com.company.documents.service.NarrativeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.api.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.validation.Valid;
import java.net.URI;

/**
 * Narrative document authoring and lifecycle endpoints.
 *
 * <h2>Why the lifecycle transitions are POSTs to sub-resources</h2>
 * <p>{@code /draft}, {@code /verify} and {@code /restore} are actions with their own preconditions, validation
 * strictness and audit action &mdash; not partial updates of a field. Modelling verification as
 * {@code PATCH {"status":"VERIFIED"}} would invite a client to set any status it liked and would put the lifecycle
 * rules in the request body, where they can be malformed. A named endpoint per transition makes the permitted moves the
 * shape of the API.</p>
 *
 * <p>Every method binds, resolves the actor, delegates and picks a status code. No business logic, and no entity in any
 * signature.</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/documents")
@Tag(name = "Narrative documents",
     description = "Authoring and lifecycle of narrative documents. A document is created as a DRAFT, saved"
                 + " repeatedly, then verified — which locks it. Deletion is soft and reversible.")
public class NarrativeDocumentController {

    /** Repeated on every {@code {id}} path variable; kept as constants so the wording cannot drift between them. */
    private static final String DOCUMENT_ID = "Document identifier, as returned by create or search";
    private static final String EXAMPLE_ID = "3f2c8b1e-9a44-4d6f-8b21-7c5e0d9a1f34";

    /**
     * Whole-body examples for the endpoints that carry a narrative payload.
     *
     * <p>Given at body level rather than on the {@code payload} field because a payload is a configured, open shape
     * that no field-level schema can usefully constrain &mdash; and because this is what Swagger UI puts in the
     * editor when "Try it out" is pressed, so a complete body is worth more to a caller than a fragment.</p>
     */
    private static final String EXAMPLE_CREATE_BODY =
            "{\n"
            + "  \"documentType\": \"FAMILYPLANFRE\",\n"
            + "  \"patientId\": \"P123456\",\n"
            + "  \"payload\": {\n"
            + "    \"sections\": [ { \"title\": \"Plan\", \"body\": \"\" } ],\n"
            + "    \"reviewDate\": \"2026-08-01\"\n"
            + "  },\n"
            + "  \"comments\": \"initial draft\"\n"
            + "}";

    private static final String EXAMPLE_PREFILL_BODY =
            "{\n"
            + "  \"documentType\": \"FAMILYPLANFRE\",\n"
            + "  \"patientId\": \"P123456\",\n"
            + "  \"usePreFill\": true,\n"
            + "  \"preFillParameters\": { \"pFamilyPlanEvent\": \"9981\" }\n"
            + "}";

    private static final String EXAMPLE_DRAFT_BODY =
            "{\n"
            + "  \"payload\": {\n"
            + "    \"sections\": [ { \"title\": \"Plan\", \"body\": \"Family plan discussed with patient.\" } ],\n"
            + "    \"reviewDate\": \"2026-08-01\"\n"
            + "  },\n"
            + "  \"comments\": \"added body\"\n"
            + "}";

    private static final String EXAMPLE_UPDATE_BODY =
            "{\n"
            + "  \"payload\": {\n"
            + "    \"sections\": [ { \"title\": \"Plan\", \"body\": \"Family plan discussed with patient.\" } ],\n"
            + "    \"reviewDate\": \"2026-08-01\"\n"
            + "  },\n"
            + "  \"expectedVersion\": 3,\n"
            + "  \"comments\": \"incorporated review comments\"\n"
            + "}";

    private final NarrativeService narrativeService;
    private final CurrentUserProvider currentUserProvider;

    public NarrativeDocumentController(NarrativeService narrativeService,
                                       CurrentUserProvider currentUserProvider) {
        this.narrativeService = narrativeService;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * Creates a narrative document.
     *
     * <p>{@code POST /api/documents}</p>
     *
     * <p>Content comes either from the request's {@code payload} or, with {@code usePreFill=true}, from the document
     * type's configured provider &mdash; never both. The document starts as a {@code DRAFT}.</p>
     *
     * @param request creation request
     * @return {@code 201 Created} with a {@code Location} header and the created document
     */
    @Operation(operationId = "createDocument",
               summary = "Create a narrative document",
               description = "Content comes either from the request's `payload` or, with `usePreFill=true`, from the"
                           + " document type's configured provider — never both. The document starts as a DRAFT.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Created.",
                    headers = @Header(name = "Location", description = "Address of the new document",
                            schema = @Schema(type = "string")),
                    content = @Content(schema = @Schema(implementation = NarrativeDocumentResponse.class))),
            @ApiResponse(responseCode = "404", description = "No such document type.", content = @Content),
            @ApiResponse(responseCode = "502", description = "The pre-fill provider could not supply content.",
                    content = @Content)
    })
    @PostMapping
    public ResponseEntity<NarrativeDocumentResponse> create(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(schema = @Schema(implementation = CreateNarrativeDocumentRequest.class),
                            examples = {
                                    @ExampleObject(name = "With supplied content", value = EXAMPLE_CREATE_BODY),
                                    @ExampleObject(name = "From the pre-fill provider", value = EXAMPLE_PREFILL_BODY)
                            }))
            @Valid @RequestBody CreateNarrativeDocumentRequest request) {
        NarrativeDocumentResponse created = narrativeService.create(request, currentUserProvider.currentUser());

        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.getId())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }

    /**
     * Returns a document with its content.
     *
     * <p>{@code GET /api/documents/{id}}</p>
     *
     * <p>A soft-deleted document reports as {@code 404}: whether an identifier was ever a document is not something a
     * caller should be able to probe. Its history remains available through the history endpoints, which is where an
     * investigation into a deletion belongs.</p>
     *
     * @param id document identifier
     * @return the document and its payload
     */
    @Operation(operationId = "getDocument",
               summary = "Get a document with its content",
               description = "A soft-deleted document reports as 404: whether an identifier was ever a document is"
                           + " not something a caller should be able to probe. Its history remains available"
                           + " through the history endpoints.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The document and its payload."),
            @ApiResponse(responseCode = "404", description = "No such document, or it has been deleted.",
                    content = @Content)
    })
    @GetMapping("/{id}")
    public NarrativeDocumentResponse get(
            @Parameter(description = DOCUMENT_ID, example = EXAMPLE_ID) @PathVariable String id) {
        return narrativeService.get(id);
    }

    /**
     * Searches documents.
     *
     * <p>{@code GET /api/documents?patientId=P123&status=DRAFT&page=0&size=20}</p>
     *
     * <p>Results are payload-free summaries, so a search never loads clinical content. At least one of
     * {@code patientId}, {@code documentType}, {@code status} or {@code createdBy} is required: "every document in the
     * system" is not a query this API answers.</p>
     *
     * @param criteria filters and paging, bound from the query string and validated
     * @return matching summaries, most recently modified first
     */
    @Operation(operationId = "searchDocuments",
               summary = "Search documents",
               description = "Results are payload-free summaries, so a search never loads clinical content. At least"
                           + " one of `patientId`, `documentType`, `status` or `createdBy` is required: \"every"
                           + " document in the system\" is not a query this API answers. Ordered most recently"
                           + " modified first.")
    @ApiResponse(responseCode = "200", description = "One page of matching summaries.")
    @GetMapping
    public PageResponse<NarrativeDocumentSummary> search(
            @Valid @ParameterObject @ModelAttribute NarrativeDocumentSearchCriteria criteria) {
        return narrativeService.search(criteria);
    }

    /**
     * Replaces a document's content as a committed change.
     *
     * <p>{@code PUT /api/documents/{id}}</p>
     *
     * <p>Applies every configured rule except those marked verify-only. {@code expectedVersion} is mandatory; a
     * mismatch is {@code 409 Conflict}. Content identical to what is stored is accepted as a no-op and does not create
     * a revision.</p>
     *
     * @param id      document identifier
     * @param request replacement content and expected revision
     * @return the updated document
     */
    @Operation(operationId = "updateDocument",
               summary = "Replace a document's content as a committed change",
               description = "Applies every configured rule except those marked verify-only. `expectedVersion` is"
                           + " mandatory. Content identical to what is stored is accepted as a no-op and does not"
                           + " create a revision.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated document."),
            @ApiResponse(responseCode = "404", description = "No such document, or it has been deleted.",
                    content = @Content),
            @ApiResponse(responseCode = "409",
                    description = "`expectedVersion` is not the current revision, or the document is verified and"
                                + " therefore locked. Re-read, re-apply, retry.",
                    content = @Content)
    })
    @PutMapping("/{id}")
    public NarrativeDocumentResponse update(
            @Parameter(description = DOCUMENT_ID, example = EXAMPLE_ID) @PathVariable String id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(schema = @Schema(implementation = UpdateNarrativeDocumentRequest.class),
                            examples = @ExampleObject(value = EXAMPLE_UPDATE_BODY)))
            @Valid @RequestBody UpdateNarrativeDocumentRequest request) {
        return narrativeService.update(id, request, currentUserProvider.currentUser());
    }

    /**
     * Saves work in progress.
     *
     * <p>{@code POST /api/documents/{id}/draft}</p>
     *
     * <p>Lenient by design: rules marked verify-only are skipped so an incomplete narrative can be saved, and
     * {@code expectedVersion} is optional because a draft is one author's working copy. Structural rules still apply
     * &mdash; malformed content does not reach storage even as a draft.</p>
     *
     * @param id      document identifier
     * @param request draft content
     * @return the saved document
     */
    @Operation(operationId = "saveDocumentDraft",
               summary = "Save work in progress",
               description = "Lenient by design: rules marked verify-only are skipped so an incomplete narrative can"
                           + " be saved, and `expectedVersion` is optional because a draft is one author's working"
                           + " copy. Structural rules still apply — malformed content does not reach storage even as"
                           + " a draft.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The saved document."),
            @ApiResponse(responseCode = "404", description = "No such document, or it has been deleted.",
                    content = @Content),
            @ApiResponse(responseCode = "409",
                    description = "A supplied `expectedVersion` is stale, or the document is verified and therefore"
                                + " locked.",
                    content = @Content)
    })
    @PostMapping("/{id}/draft")
    public NarrativeDocumentResponse saveDraft(
            @Parameter(description = DOCUMENT_ID, example = EXAMPLE_ID) @PathVariable String id,
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(schema = @Schema(implementation = SaveDraftRequest.class),
                            examples = @ExampleObject(value = EXAMPLE_DRAFT_BODY)))
            @Valid @RequestBody SaveDraftRequest request) {
        return narrativeService.saveDraft(id, request, currentUserProvider.currentUser());
    }

    /**
     * Signs a document off and locks it.
     *
     * <p>{@code POST /api/documents/{id}/verify}</p>
     *
     * <p>Carries no content: verification attests to what is already stored, and the full rule set including verify-only
     * rules is applied to it. {@code expectedVersion} is mandatory because signing off a revision other than the one the
     * verifier read is exactly the failure this guards against. After this the content is immutable.</p>
     *
     * @param id      document identifier
     * @param request expected revision and optional sign-off note
     * @return the verified, locked document
     */
    @Operation(operationId = "verifyDocument",
               summary = "Sign a document off and lock it",
               description = "Carries no content: verification attests to what is already stored, and the full rule"
                           + " set including verify-only rules is applied to it. `expectedVersion` is mandatory"
                           + " because signing off a revision other than the one the verifier read is exactly the"
                           + " failure this guards against. After this the content is immutable.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The verified, locked document."),
            @ApiResponse(responseCode = "400",
                    description = "The stored content failed a validation rule; `fieldErrors` names each one."
                                + " Correct the content and save it before verifying again.",
                    content = @Content),
            @ApiResponse(responseCode = "404", description = "No such document, or it has been deleted.",
                    content = @Content),
            @ApiResponse(responseCode = "409",
                    description = "`expectedVersion` is not the current revision, or the document is already"
                                + " verified.",
                    content = @Content)
    })
    @PostMapping("/{id}/verify")
    public NarrativeDocumentResponse verify(
            @Parameter(description = DOCUMENT_ID, example = EXAMPLE_ID) @PathVariable String id,
            @Valid @RequestBody VerifyDocumentRequest request) {
        return narrativeService.verify(id, request, currentUserProvider.currentUser());
    }

    /**
     * Soft deletes a document.
     *
     * <p>{@code DELETE /api/documents/{id}?comments=superseded%20by%20revised%20plan}</p>
     *
     * <p>The reason is a query parameter rather than a body because request bodies on {@code DELETE} are permitted by
     * the specification but dropped by enough proxies and client libraries to be unreliable. The content stays in
     * storage and the document remains restorable.</p>
     *
     * @param id       document identifier
     * @param comments optional reason recorded on the audit entry
     * @return {@code 204 No Content}
     */
    @Operation(operationId = "deleteDocument",
               summary = "Soft delete a document",
               description = "The reason is a query parameter rather than a body because request bodies on DELETE are"
                           + " permitted by the specification but dropped by enough proxies and client libraries to be"
                           + " unreliable. The content stays in storage and the document remains restorable.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Deleted.", content = @Content),
            @ApiResponse(responseCode = "404", description = "No such document, or it is already deleted.",
                    content = @Content)
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @Parameter(description = DOCUMENT_ID, example = EXAMPLE_ID) @PathVariable String id,
            @Parameter(description = "Reason recorded on the DELETE audit entry",
                    example = "superseded by revised plan")
            @RequestParam(required = false) String comments) {
        narrativeService.delete(id, comments, currentUserProvider.currentUser());
        return ResponseEntity.noContent().build();
    }

    /**
     * Restores a soft-deleted document.
     *
     * <p>{@code POST /api/documents/{id}/restore}</p>
     *
     * <p>Always returns the document to {@code DRAFT}, even if it was verified when deleted, so a human re-confirms
     * sign-off rather than inheriting an attestation across a deletion.</p>
     *
     * @param id      document identifier
     * @param request optional reason; the body may be omitted entirely
     * @return the restored document, in {@code DRAFT}
     */
    @Operation(operationId = "restoreDocument",
               summary = "Restore a soft-deleted document",
               description = "Always returns the document to DRAFT, even if it was verified when deleted, so a human"
                           + " re-confirms sign-off rather than inheriting an attestation across a deletion. The body"
                           + " may be omitted entirely.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The restored document, in DRAFT."),
            @ApiResponse(responseCode = "404", description = "No such document.", content = @Content),
            @ApiResponse(responseCode = "409", description = "The document is not deleted, so there is nothing to"
                                                           + " restore.", content = @Content)
    })
    @PostMapping("/{id}/restore")
    public NarrativeDocumentResponse restore(
            @Parameter(description = DOCUMENT_ID, example = EXAMPLE_ID) @PathVariable String id,
            @Valid @RequestBody(required = false) RestoreDocumentRequest request) {
        return narrativeService.restore(id, request, currentUserProvider.currentUser());
    }
}
