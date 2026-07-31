package com.company.documents.entity.json;

import com.company.documents.entity.enums.ServiceType;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import javax.validation.Valid;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import java.io.Serializable;

/**
 * Pre-fill configuration of a document type: which upstream service supplies the initial content of a
 * new narrative, and how its request and response are shaped.
 *
 * <p>Replaces the legacy {@code <preFillMetaData>} XML element. This is a value object, not an
 * entity: it has no identity of its own and is persisted as a JSON column on
 * {@link com.company.documents.entity.DocumentMetadata} through
 * {@link com.company.documents.config.PreFillConfigConverter}. Modelling it as JSON rather than as
 * four normalised tables is deliberate &mdash; the configuration is always read and written as a
 * whole, is never queried by its inner fields, and its shape varies per provider.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(description = "Which upstream service supplies the initial content of a new narrative, and how its request"
                    + " and response are shaped. Replaces the legacy `<preFillMetaData>` XML element.")
public class PreFillConfig implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Transport used to reach the provider. */
    @NotNull(message = "preFill serviceType is required")
    @Schema(description = "Transport used to reach the provider")
    private ServiceType serviceType;

    /**
     * Provider address, relative to the configured pre-fill gateway
     * (for example {@code familyplan/getFamilyPlanDetail}).
     */
    @NotBlank(message = "preFill serviceName is required")
    @Schema(description = "Provider address, relative to the configured pre-fill gateway",
            example = "familyplan/getFamilyPlanDetail")
    private String serviceName;

    /** Request contract. */
    @Valid
    @NotNull(message = "preFill input is required")
    @Schema(description = "Request contract")
    private PreFillInput input;

    /** Response contract. */
    @Valid
    @NotNull(message = "preFill output is required")
    @Schema(description = "Response contract")
    private PreFillOutput output;

    /**
     * Read timeout in milliseconds for the provider call. {@code null} means "use the gateway
     * default", keeping existing metadata valid without a migration.
     */
    @Schema(description = "Read timeout in milliseconds for the provider call. Omit to use the gateway default.",
            example = "5000")
    private Integer timeoutMillis;
}
