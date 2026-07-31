package com.company.documents.dto.narrative;

import com.company.documents.entity.enums.DocumentStatus;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Payload-free projection of a narrative document, returned by search.
 *
 * <p>This type is the reason the payload is not a column on the document header. A search hitting a
 * hundred documents reads a hundred narrow rows; it never touches the storage adapter, never
 * materialises a megabyte of clinical text, and never risks that content reaching a log or a cache it
 * was not meant for. Clients fetch the payload for the one document they open.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Payload-free projection of a narrative document, returned by search. A search hitting a"
                    + " hundred documents therefore reads a hundred narrow rows and never materialises clinical"
                    + " content. Fetch the payload for the one document you open.")
public class NarrativeDocumentSummary {

    @Schema(description = "Opaque document identifier", example = "3f2c8b1e-9a44-4d6f-8b21-7c5e0d9a1f34")
    private String id;

    @Schema(example = "FAMILYPLANFRE")
    private String documentType;

    @Schema(example = "P123456")
    private String patientId;

    private DocumentStatus status;

    /** Whether this document may still be modified, per the lifecycle rules. */
    @Schema(description = "Whether this document may still be modified, per the lifecycle rules")
    private boolean editable;

    private String createdBy;

    private LocalDateTime createdDate;

    private String modifiedBy;

    private LocalDateTime modifiedDate;

    private String verifiedBy;

    private LocalDateTime verifiedDate;

    @Schema(description = "Current revision. Echo this back as `expectedVersion` when updating or verifying.",
            example = "3")
    private Long version;
}
