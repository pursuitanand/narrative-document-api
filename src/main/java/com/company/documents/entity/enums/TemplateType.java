package com.company.documents.entity.enums;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Rendering strategy of a document type.
 *
 * <p>Persisted as a {@code VARCHAR} via {@link javax.persistence.EnumType#STRING} so that adding a
 * new constant never renumbers the existing rows.</p>
 */
@Schema(description = "Rendering strategy of a document type. NARRATIVE is a free-form body authored by a"
                    + " clinician, FORM is a fixed set of fields rendered from a form definition, REPORT is a"
                    + " read-only rendering of data owned by another system.")
public enum TemplateType {

    /** Free-form narrative body authored by a clinician. */
    NARRATIVE,

    /** Fixed set of fields rendered from a form definition. */
    FORM,

    /** Read-only rendering of data owned by another system. */
    REPORT
}
