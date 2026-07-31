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
 * Request body of {@code POST /api/documents/{id}/draft}: an interim checkpoint of work in progress.
 *
 * <p>Two things separate a draft save from {@link UpdateNarrativeDocumentRequest}:</p>
 * <ul>
 *     <li><b>Lenient validation.</b> Only rules that are structurally required are applied; rules
 *         configured as verify-only are skipped, so an author can save an incomplete narrative and come
 *         back to it. A draft that fails a hard rule is still rejected &mdash; malformed content must not
 *         reach storage.</li>
 *     <li><b>Optional {@code expectedVersion}.</b> A draft is a single author's working copy, saved
 *         repeatedly from one editor session; forcing a version echo on every keystroke-driven autosave
 *         buys nothing. Supplying it is still honoured and still enforced.</li>
 * </ul>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "An interim checkpoint of work in progress. Validation is lenient — verify-only rules are"
                    + " skipped — and `expectedVersion` is optional, because a draft is one author's working copy.")
public class SaveDraftRequest {

    /** Work-in-progress narrative content. */
    @NotNull(message = "payload is required")
    private JsonNode payload;

    /** Revision the client last read. Optional; when supplied, a mismatch is a {@code 409 Conflict}. */
    @Schema(description = "Revision the client last read. Optional here; when supplied it is enforced and a"
                        + " mismatch is a 409.", example = "3")
    private Long expectedVersion;

    /** Optional reason recorded on the {@code UPDATE} audit entry. */
    @Size(max = 500, message = "comments must not exceed 500 characters")
    @Schema(description = "Reason recorded on the UPDATE audit entry", example = "added body")
    private String comments;
}
