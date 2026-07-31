package com.company.documents.dto.narrative;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

/**
 * Request body of {@code PUT /api/documents/{id}}: a committed replacement of the narrative content.
 *
 * <p>Distinct from {@link SaveDraftRequest}, which carries the same content but different guarantees:
 * a draft save is a lenient checkpoint, whereas this operation applies every configured validation rule
 * that is not marked verify-only and requires the client to prove it edited the current revision.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "A committed replacement of the narrative content. Unlike a draft save, every configured rule"
                    + " that is not verify-only is applied and `expectedVersion` is mandatory.")
public class UpdateNarrativeDocumentRequest {

    /** Replacement narrative content. */
    @NotNull(message = "payload is required")
    private JsonNode payload;

    /**
     * Revision the client last read.
     *
     * <p>Required here. The {@code @Version} column protects concurrent transactions, but a REST update
     * re-reads the row in a fresh transaction, so two sequential requests built from the same read would
     * both succeed and the earlier edit would be lost without trace. A mismatch is reported as
     * {@code 409 Conflict}.</p>
     */
    @NotNull(message = "expectedVersion is required to prevent a lost update")
    @Schema(description = "Revision the client last read, echoed back to prove it edited the current one."
                        + " A mismatch is a 409.", example = "3")
    private Long expectedVersion;

    /** Optional reason recorded on the {@code UPDATE} audit entry. */
    @Size(max = 500, message = "comments must not exceed 500 characters")
    @Schema(description = "Reason recorded on the UPDATE audit entry", example = "incorporated review comments")
    private String comments;
}
