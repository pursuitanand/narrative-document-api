package com.company.documents.dto.audit;

import com.company.documents.entity.enums.AuditAction;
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
 * One historical version of a document's content, reconstructed from its audit trail.
 *
 * <p>Because every audit entry stores a complete snapshot rather than a diff, any version can be served
 * from a single row &mdash; no replaying of a change chain, and no risk that one corrupt entry makes
 * every later version unreadable.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "One historical version of a document's content, reconstructed from its audit trail. Every"
                    + " entry stores a complete snapshot rather than a diff, so no corrupt entry can make every"
                    + " later version unreadable.")
public class DocumentVersionResponse {

    @Schema(example = "3f2c8b1e-9a44-4d6f-8b21-7c5e0d9a1f34")
    private String documentId;

    @Schema(example = "FAMILYPLANFRE")
    private String documentType;

    /** Revision this snapshot represents. */
    @Schema(description = "Revision this snapshot represents", example = "3")
    private Long revision;

    /** Action that produced this revision. */
    @Schema(description = "Action that produced this revision")
    private AuditAction action;

    /** Lifecycle state at this revision. */
    @Schema(description = "Lifecycle state at this revision")
    private DocumentStatus status;

    /** Content as it stood at this revision; absent for a {@code DELETE} entry. */
    private JsonNode payload;

    @Schema(example = "jsmith")
    private String modifiedBy;

    private LocalDateTime modifiedDate;

    @Schema(example = "added body")
    private String comments;
}
