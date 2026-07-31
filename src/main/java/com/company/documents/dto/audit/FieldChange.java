package com.company.documents.dto.audit;

import com.company.documents.entity.enums.ChangeType;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A single difference between two versions of a narrative payload.
 *
 * <p>{@link #path} is a JSON pointer, the same addressing scheme the {@code fieldPath} of a
 * {@link com.company.documents.entity.json.ValidationRule} uses, so a change and the rule that governs it are
 * named identically.</p>
 *
 * <p>Values are kept as {@link JsonNode} rather than flattened to strings so that a client can tell
 * {@code "null"} from {@code null}, and {@code 1} from {@code "1"}, when presenting a change to a
 * reviewer.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "A single difference between two versions of a narrative payload. Values are kept as raw JSON"
                    + " rather than flattened to strings, so a reviewer can tell `\"null\"` from `null` and `1`"
                    + " from `\"1\"`.")
public class FieldChange {

    /** JSON pointer to the changed location, for example {@code /sections/0/body}. */
    @Schema(description = "JSON pointer to the changed location — the same addressing scheme a validation rule's"
                        + " `fieldPath` uses, so a change and the rule that governs it are named identically",
            example = "/sections/0/body")
    private String path;

    /** What kind of change this is. */
    @Schema(description = "What kind of change this is")
    private ChangeType changeType;

    /** Value in the older version; absent for {@link ChangeType#ADDED}. */
    private JsonNode oldValue;

    /** Value in the newer version; absent for {@link ChangeType#REMOVED}. */
    private JsonNode newValue;
}
