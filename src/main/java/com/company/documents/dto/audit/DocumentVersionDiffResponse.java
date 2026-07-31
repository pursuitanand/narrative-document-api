package com.company.documents.dto.audit;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Field-level comparison of two revisions of one document.
 *
 * <p>Serves the requirement that history let users "compare changes". The diff is computed on read from
 * the two stored snapshots and never persisted: a stored diff would be a second source of truth that
 * could disagree with the snapshots it describes.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Field-level comparison of two revisions. Computed on read from the two stored snapshots and"
                    + " never persisted: a stored diff would be a second source of truth that could disagree with"
                    + " the snapshots it describes.")
public class DocumentVersionDiffResponse {

    @Schema(example = "3f2c8b1e-9a44-4d6f-8b21-7c5e0d9a1f34")
    private String documentId;

    /** Older revision being compared. */
    @Schema(description = "Older revision being compared", example = "2")
    private Long fromRevision;

    /** Newer revision being compared. */
    @Schema(description = "Newer revision being compared", example = "5")
    private Long toRevision;

    /** Caller that produced {@link #toRevision}, so a diff answers "who changed this". */
    @Schema(description = "Caller that produced `toRevision`, so a diff answers \"who changed this\"",
            example = "jsmith")
    private String changedBy;

    /** Differences, ordered by JSON pointer for a stable presentation. */
    @Schema(description = "Differences, ordered by JSON pointer for a stable presentation")
    private List<FieldChange> changes;

    /** Number of differences found; {@code 0} when the two revisions are identical. */
    @Schema(description = "Number of differences found; 0 when the two revisions are identical", example = "2")
    private int changeCount;
}
