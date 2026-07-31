package com.company.documents.dto.narrative;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.constraints.Size;

/**
 * Request body of {@code POST /api/documents/{id}/restore}: recovery of a soft-deleted document.
 *
 * <p>A restore always returns the document to {@link com.company.documents.entity.enums.DocumentStatus#DRAFT},
 * even if it was verified when deleted, so that a human re-confirms sign-off. The client therefore has
 * nothing to choose here beyond a reason, which the {@code RESTORE} audit entry records.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Recovery of a soft-deleted document. There is nothing to choose beyond a reason: a restore"
                    + " always returns the document to DRAFT, even if it was verified when deleted.")
public class RestoreDocumentRequest {

    /** Reason for the recovery, recorded on the {@code RESTORE} audit entry. */
    @Size(max = 500, message = "comments must not exceed 500 characters")
    @Schema(description = "Reason recorded on the RESTORE audit entry", example = "deleted in error")
    private String comments;
}
