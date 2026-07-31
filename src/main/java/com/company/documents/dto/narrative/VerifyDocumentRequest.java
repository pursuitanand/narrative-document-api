package com.company.documents.dto.narrative;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

/**
 * Request body of {@code POST /api/documents/{id}/verify}: sign-off, which locks the document.
 *
 * <p>Carries no payload. Verification attests to content that has already been saved; accepting content
 * here would let a caller sign off on something no one reviewed. The client saves, re-reads, then
 * verifies the revision it read.</p>
 *
 * <p>{@link #expectedVersion} is mandatory for exactly that reason: signing off a revision other than
 * the one the verifier looked at is the failure this field exists to prevent.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Sign-off, which locks the document. Carries no content: verification attests to what is"
                    + " already stored. Save, re-read, then verify the revision you read.")
public class VerifyDocumentRequest {

    /** Revision being signed off. A mismatch is reported as {@code 409 Conflict}. */
    @NotNull(message = "expectedVersion is required: sign-off must name the revision being verified")
    @Schema(description = "Revision being signed off. Mandatory: signing off a revision other than the one the"
                        + " verifier read is the failure this field prevents. A mismatch is a 409.", example = "4")
    private Long expectedVersion;

    /** Optional note recorded on the {@code VERIFY} audit entry. */
    @Size(max = 500, message = "comments must not exceed 500 characters")
    @Schema(description = "Note recorded on the VERIFY audit entry", example = "reviewed and signed off")
    private String comments;
}
