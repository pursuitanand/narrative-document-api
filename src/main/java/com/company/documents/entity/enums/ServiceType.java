package com.company.documents.entity.enums;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Transport used to reach the pre-fill provider service.
 *
 * <p>Mirrors the legacy {@code <serviceType>} XML element. Only {@link #REST} is wired today; the
 * remaining constants exist because the legacy configuration files contain them and metadata must be
 * migratable without loss.</p>
 */
@Schema(description = "Transport used to reach the pre-fill provider. Only REST is wired today; the remaining"
                    + " constants exist because legacy configuration files contain them and metadata must be"
                    + " migratable without loss.")
public enum ServiceType {

    /** HTTP/JSON service addressed by relative path. */
    REST,

    /** SOAP endpoint. */
    SOAP,

    /** In-process bean invocation. */
    LOCAL
}
