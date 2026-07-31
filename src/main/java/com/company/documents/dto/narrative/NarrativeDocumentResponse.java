package com.company.documents.dto.narrative;

import com.company.documents.entity.enums.DocumentStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Full representation of a narrative document, returned by the single-document endpoints.
 *
 * <p>Storage details ({@code storageTarget}, {@code storageRef}, {@code contentHash}) are deliberately
 * omitted. They are how this service happens to persist content today; publishing them would turn an
 * internal decision into a client contract and make the planned move to object storage a breaking
 * change.</p>
 *
 * <p>{@link #editable} is computed server-side rather than left to the client to infer from
 * {@link #status}. The lifecycle rules live in one place &mdash;
 * {@link DocumentStatus#isEditable()} &mdash; and every UI that hides an edit button reads the same
 * answer the API will enforce.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "A narrative document with its content. Storage details are deliberately omitted: they are"
                    + " how this service happens to persist content today, and publishing them would turn an"
                    + " internal decision into a client contract.")
public class NarrativeDocumentResponse {

    /** Opaque document identifier. */
    @Schema(description = "Opaque document identifier", example = "3f2c8b1e-9a44-4d6f-8b21-7c5e0d9a1f34")
    private String id;

    @Schema(description = "Document type this document is an instance of", example = "FAMILYPLANFRE")
    private String documentType;

    @Schema(description = "Subject of the narrative", example = "P123456")
    private String patientId;

    @Schema(description = "Lifecycle state")
    private DocumentStatus status;

    /** The narrative content, exactly as stored. */
    private JsonNode payload;

    /** Whether this document may still be modified, per the lifecycle rules. */
    @Schema(description = "Whether this document may still be modified. Computed server-side from the lifecycle"
                        + " rules, so a UI hiding an edit button reads the same answer the API will enforce.")
    private boolean editable;

    @Schema(description = "Caller that created the document", example = "jsmith")
    private String createdBy;

    private LocalDateTime createdDate;

    @Schema(description = "Caller that last modified the document", example = "jsmith")
    private String modifiedBy;

    private LocalDateTime modifiedDate;

    /** Caller that signed the document off; absent until verified. */
    @Schema(description = "Caller that signed the document off; absent until verified", example = "rjones")
    private String verifiedBy;

    /** Instant of sign-off; absent until verified. */
    @Schema(description = "Instant of sign-off; absent until verified")
    private LocalDateTime verifiedDate;

    /** Current revision; echo back when updating or verifying. */
    @Schema(description = "Current revision. Echo this back as `expectedVersion` when updating or verifying.",
            example = "3")
    private Long version;
}
