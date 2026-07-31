package com.company.documents.controller;

import com.company.documents.dto.common.PageResponse;
import com.company.documents.dto.metadata.CreateDocumentMetadataRequest;
import com.company.documents.dto.metadata.DocumentMetadataResponse;
import com.company.documents.dto.metadata.DocumentMetadataSearchCriteria;
import com.company.documents.dto.metadata.UpdateDocumentMetadataRequest;
import com.company.documents.service.CurrentUserProvider;
import com.company.documents.service.MetadataService;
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
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.validation.Valid;
import java.net.URI;

/**
 * Document-type configuration endpoints &mdash; the API that replaces editing XML config files.
 *
 * <h2>What a controller does here, and what it does not</h2>
 * <p>Each method does exactly four things: bind and validate the request, resolve the acting user, delegate to
 * {@link MetadataService}, and choose the HTTP status. There is no branching on domain state, no orchestration and no
 * error handling &mdash; failures propagate to {@code GlobalExceptionHandler}, which is the only place that turns an
 * exception into a response body. A rule enforced here rather than in the service would apply only to callers who
 * arrived over HTTP.</p>
 *
 * <p>Entities never appear in these signatures. Every request and response is a DTO, so a persistence change cannot
 * become a breaking API change.</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/document-metadata")
@Tag(name = "Document metadata",
     description = "Configuration of document *types*: rendering strategy, pre-fill provider and validation rules."
                 + " Reads address a type by its business key; writes address the row by its surrogate id, because"
                 + " the key is immutable. Retirement is a soft delete — the row is never removed, since documents"
                 + " reference their type by name.")
public class DocumentMetadataController {

    /** The surrogate-key path variable is described identically on all three endpoints that take it. */
    private static final String METADATA_ID = "Surrogate key of the configuration, as returned in `id`";

    /**
     * The seeded {@code FAMILYPLANFRE} configuration, which is the legacy XML example expressed in the JSON model.
     *
     * <p>A worked example carries this body's meaning far better than field descriptions can: the nesting of
     * {@code preFill.input.parameters} and the relationship between a rule's {@code ruleType} and its {@code value}
     * are only obvious once seen filled in.</p>
     */
    private static final String EXAMPLE_CREATE_BODY =
            "{\n"
            + "  \"documentType\": \"FAMILYPLANFRE\",\n"
            + "  \"displayName\": \"Family Plan\",\n"
            + "  \"category\": \"Family\",\n"
            + "  \"templateType\": \"NARRATIVE\",\n"
            + "  \"hasFooter\": true,\n"
            + "  \"displayOnly\": false,\n"
            + "  \"storageTarget\": \"family_plan_documents\",\n"
            + "  \"preFill\": {\n"
            + "    \"serviceType\": \"REST\",\n"
            + "    \"serviceName\": \"familyplan/getFamilyPlanDetail\",\n"
            + "    \"input\": {\n"
            + "      \"className\": \"org.prs.impact.xmlstruct.inputstructs.REST00SI\",\n"
            + "      \"parameters\": [ {\n"
            + "        \"name\": \"idFamilyPlanEvent\",\n"
            + "        \"requestName\": \"pFamilyPlanEvent\",\n"
            + "        \"type\": \"INTEGER\",\n"
            + "        \"required\": true,\n"
            + "        \"setMethod\": \"setIdFamilyPlanEvent\"\n"
            + "      } ]\n"
            + "    },\n"
            + "    \"output\": {\n"
            + "      \"className\": \"org.prs.impact.xmlstruct.outputstructs.REST00SO\",\n"
            + "      \"getter\": \"getPrefillData\"\n"
            + "    }\n"
            + "  },\n"
            + "  \"validationRules\": [ {\n"
            + "    \"fieldPath\": \"/sections/0/body\",\n"
            + "    \"ruleType\": \"MAX_LENGTH\",\n"
            + "    \"value\": \"20000\",\n"
            + "    \"message\": \"Narrative body exceeds the permitted length\",\n"
            + "    \"verifyOnly\": false\n"
            + "  } ]\n"
            + "}";

    private final MetadataService metadataService;
    private final CurrentUserProvider currentUserProvider;

    public DocumentMetadataController(MetadataService metadataService,
                                      CurrentUserProvider currentUserProvider) {
        this.metadataService = metadataService;
        this.currentUserProvider = currentUserProvider;
    }

    /**
     * Lists document-type configurations.
     *
     * <p>{@code GET /api/document-metadata?category=Family&templateType=NARRATIVE&page=0&size=20}</p>
     *
     * <p>Filters are optional and combine with AND. Retired configurations are excluded unless
     * {@code includeInactive=true} is supplied explicitly.</p>
     *
     * @param criteria filters and paging, bound from the query string and validated
     * @return matching configurations, ordered for presentation in a document picker
     */
    @Operation(operationId = "searchDocumentMetadata",
               summary = "List document-type configurations",
               description = "Filters are optional and combine with AND. Retired configurations are excluded unless"
                           + " `includeInactive=true` is supplied explicitly. Ordered for presentation in a document"
                           + " picker.")
    @ApiResponse(responseCode = "200", description = "One page of matching configurations.")
    @GetMapping
    public PageResponse<DocumentMetadataResponse> search(
            @Valid @ParameterObject @ModelAttribute DocumentMetadataSearchCriteria criteria) {
        return metadataService.search(criteria);
    }

    /**
     * Returns one configuration by business key.
     *
     * <p>{@code GET /api/document-metadata/FAMILYPLANFRE}</p>
     *
     * <p>Addressed by business key rather than surrogate id because that is the identifier callers already hold: a
     * document carries its type name, not a metadata row number. Retired types resolve too, so a historical document
     * can always find the configuration it was authored under.</p>
     *
     * @param documentType business key, matched case-insensitively
     * @return the configuration
     */
    @Operation(operationId = "getDocumentMetadata",
               summary = "Get one configuration by business key",
               description = "Addressed by business key rather than surrogate id because that is the identifier"
                           + " callers already hold: a document carries its type name, not a metadata row number."
                           + " Retired types resolve too, so a historical document can always find the configuration"
                           + " it was authored under.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The configuration."),
            @ApiResponse(responseCode = "404", description = "No configuration with that key.", content = @Content)
    })
    @GetMapping("/{documentType}")
    public DocumentMetadataResponse getByDocumentType(
            @Parameter(description = "Business key, matched case-insensitively", example = "FAMILYPLANFRE")
            @PathVariable String documentType) {
        return metadataService.getByDocumentType(documentType);
    }

    /**
     * Registers a new document type.
     *
     * <p>{@code POST /api/document-metadata}</p>
     *
     * @param request configuration to register
     * @return {@code 201 Created} with a {@code Location} header addressing the new configuration by business key
     */
    @Operation(operationId = "createDocumentMetadata",
               summary = "Register a new document type",
               description = "The `documentType` key is immutable once registered. A key that already exists —"
                           + " including one that has been retired — is a 409; restoring the retired configuration"
                           + " is the way back.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Registered.",
                    headers = @Header(name = "Location",
                            description = "Address of the new configuration, by business key",
                            schema = @Schema(type = "string")),
                    content = @Content(schema = @Schema(implementation = DocumentMetadataResponse.class))),
            @ApiResponse(responseCode = "409", description = "That `documentType` is already registered.",
                    content = @Content)
    })
    @PostMapping
    public ResponseEntity<DocumentMetadataResponse> create(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    content = @Content(schema = @Schema(implementation = CreateDocumentMetadataRequest.class),
                            examples = @ExampleObject(name = "Legacy FAMILYPLANFRE configuration",
                                    value = EXAMPLE_CREATE_BODY)))
            @Valid @RequestBody CreateDocumentMetadataRequest request) {
        DocumentMetadataResponse created = metadataService.create(request, currentUserProvider.currentUser());

        // Built from the current request rather than hard-coded, so the header stays correct behind a context path or
        // a reverse proxy that rewrites the base path.
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{documentType}")
                .buildAndExpand(created.getDocumentType())
                .toUri();

        return ResponseEntity.created(location).body(created);
    }

    /**
     * Replaces a configuration in full.
     *
     * <p>{@code PUT /api/document-metadata/{id}}</p>
     *
     * <p>Addressed by surrogate id, unlike the read: the key is immutable, so an update targets a row rather than a
     * name. PUT semantics are strict &mdash; an omitted {@code preFill} block removes the pre-fill configuration.
     * {@code expectedVersion} is mandatory and a mismatch is {@code 409 Conflict}.</p>
     *
     * @param id      surrogate key of the configuration
     * @param request replacement configuration
     * @return the updated configuration
     */
    @Operation(operationId = "updateDocumentMetadata",
               summary = "Replace a configuration in full",
               description = "PUT semantics are strict — an omitted `preFill` block removes the pre-fill"
                           + " configuration. `documentType` and `active` cannot be changed here; reactivation has"
                           + " its own endpoint. `expectedVersion` is mandatory.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The updated configuration."),
            @ApiResponse(responseCode = "404", description = "No configuration with that id.", content = @Content),
            @ApiResponse(responseCode = "409",
                    description = "`expectedVersion` is not the current revision. Re-read, re-apply, retry.",
                    content = @Content)
    })
    @PutMapping("/{id}")
    public DocumentMetadataResponse update(
            @Parameter(description = METADATA_ID, example = "42") @PathVariable Long id,
            @Valid @RequestBody UpdateDocumentMetadataRequest request) {
        return metadataService.update(id, request, currentUserProvider.currentUser());
    }

    /**
     * Retires a document type. Soft delete only.
     *
     * <p>{@code DELETE /api/document-metadata/{id}}</p>
     *
     * <p>The row is never removed: documents reference their type by name, so a hard delete would strand every
     * document authored against it. Retiring stops new authoring and hides the type from pickers while leaving existing
     * documents fully readable. Idempotent, so a client retrying after a timeout does not see an error.</p>
     *
     * @param id surrogate key of the configuration
     * @return {@code 204 No Content}
     */
    @Operation(operationId = "retireDocumentMetadata",
               summary = "Retire a document type (soft delete)",
               description = "The row is never removed: documents reference their type by name, so a hard delete"
                           + " would strand every document authored against it. Retiring stops new authoring and"
                           + " hides the type from pickers while leaving existing documents fully readable."
                           + " Idempotent — retiring an already-retired type is still a 204.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Retired.", content = @Content),
            @ApiResponse(responseCode = "404", description = "No configuration with that id.", content = @Content)
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> retire(
            @Parameter(description = METADATA_ID, example = "42") @PathVariable Long id) {
        metadataService.retire(id, currentUserProvider.currentUser());
        return ResponseEntity.noContent().build();
    }

    /**
     * Returns a retired document type to service.
     *
     * <p>{@code POST /api/document-metadata/{id}/restore}</p>
     *
     * <p>The counterpart to retirement, and the correct response to a {@code 409} on create: a retired key cannot be
     * re-registered, so restoring is the only way back.</p>
     *
     * @param id surrogate key of the configuration
     * @return the reactivated configuration
     */
    @Operation(operationId = "restoreDocumentMetadata",
               summary = "Return a retired document type to service",
               description = "The counterpart to retirement, and the correct response to a 409 on create: a retired"
                           + " key cannot be re-registered, so restoring is the only way back.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The reactivated configuration."),
            @ApiResponse(responseCode = "404", description = "No configuration with that id.", content = @Content)
    })
    @PostMapping("/{id}/restore")
    public DocumentMetadataResponse restore(
            @Parameter(description = METADATA_ID, example = "42") @PathVariable Long id) {
        return metadataService.restore(id, currentUserProvider.currentUser());
    }
}
