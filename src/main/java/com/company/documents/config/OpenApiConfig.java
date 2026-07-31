package com.company.documents.config;

import com.company.documents.dto.common.ApiErrorResponse;
import com.fasterxml.jackson.databind.JsonNode;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.SpringDocUtils;
import org.springdoc.core.customizers.OpenApiCustomiser;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

/**
 * Publishes the OpenAPI 3 description of this service and the Swagger UI that renders it.
 *
 * <h2>Generated, not written</h2>
 * <p>The description is derived from the controllers and DTOs at runtime, so it cannot drift from the code that
 * serves the requests. A hand-maintained specification file would be a second source of truth that is correct
 * only until the next merge.</p>
 *
 * <h2>What is configured here rather than annotated</h2>
 * <p>Two things belong to the API as a whole rather than to any one endpoint, and are therefore assembled once:</p>
 * <ul>
 *     <li><b>Caller identity.</b> The header named by {@code nds.security.user-header} is declared as a security
 *         scheme rather than repeated as a {@code @Parameter} on every mutating method. Swagger UI then offers it
 *         in the <em>Authorize</em> dialog and sends it with every try-it-out request, which is what makes the UI
 *         usable for exercising the audit trail. Declaring the scheme also states the header's real role: it is
 *         how the service establishes who is acting, not an incidental input.</li>
 *     <li><b>The shared failure responses.</b> {@code GlobalExceptionHandler} is the only producer of error bodies
 *         in the service, so every operation can fail in the same two ways. {@link #commonErrorResponses()} adds
 *         those to each operation centrally, mirroring in the specification the fact that they are handled in one
 *         place. Statuses that carry endpoint-specific meaning &mdash; {@code 404}, {@code 409}, {@code 502}
 *         &mdash; stay annotated on the endpoint they mean something for.</li>
 * </ul>
 *
 * <p>No {@code servers} block is declared. The default relative server means the UI issues requests against
 * whatever host served it, so the page keeps working behind a context path or a reverse proxy that a hard-coded
 * base URL would break.</p>
 */
@Configuration
public class OpenApiConfig {

    static {
        // Narrative payloads and diff values are typed as JsonNode because their shape is configured per document
        // type. Left alone, swagger publishes a component schema literally named "JsonNode" and every such field as
        // a $ref to it — a Jackson class name in the contract, and OpenAPI 3.0 forbids siblings of a $ref, so a
        // per-field description would be discarded anyway. Resolving the type to one described free-form object
        // fixes both, and the description below is true of every field that has this type.
        SpringDocUtils.getConfig().replaceWithSchema(JsonNode.class, new ObjectSchema()
                .description("Arbitrary JSON. Its shape is defined per document type by configuration, not by this"
                        + " service's compiled contract, so it is described here only as an object; the document"
                        + " type's configured validation rules are what check its contents."));
    }

    /** Name of the security scheme; referenced from the requirement, never shown to callers. */
    private static final String IDENTITY_SCHEME = "callerIdentity";

    private static final String ERROR_SCHEMA_REF = "#/components/schemas/ApiErrorResponse";

    private static final String DESCRIPTION =
            "Document metadata and narrative document management.\n\n"
            + "**Two resource families.** `/api/document-metadata` configures document *types* — the rendering "
            + "strategy, pre-fill provider and validation rules that used to live in XML config files. "
            + "`/api/documents` authors *instances* of those types, and `/api/documents/{id}/history`, "
            + "`/versions` and `/diff` read their audit trail.\n\n"
            + "**Lifecycle transitions are named endpoints.** A document moves through its lifecycle by "
            + "`POST`ing to `/draft`, `/verify` or `/restore`, not by writing a status field. Each transition has "
            + "its own preconditions, validation strictness and audit action.\n\n"
            + "**Optimistic concurrency.** Reads return a `version`; writes echo it back as `expectedVersion`. "
            + "A mismatch is `409 Conflict` and means: re-read, re-apply, retry. It is mandatory everywhere "
            + "except a draft save, which is one author's working copy.\n\n"
            + "**Errors.** Every failure returns the same `ApiErrorResponse` shape. Branch on the stable "
            + "`errorCode`, not on `message`, which is prose and will be reworded.";

    /**
     * @param buildProperties Maven coordinates written by the {@code build-info} goal; absent when classes were
     *                        compiled without it, which is why it is resolved through an {@link ObjectProvider}
     *                        rather than injected directly
     * @return the document-wide description: title, version and the identity scheme
     */
    @Bean
    public OpenAPI narrativeDocumentOpenApi(NdsProperties properties,
                                            ObjectProvider<BuildProperties> buildProperties) {
        BuildProperties build = buildProperties.getIfAvailable();

        SecurityScheme identity = new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.HEADER)
                .name(properties.getSecurity().getUserHeader())
                .description("Identity of the acting caller, recorded on every audit entry this request produces."
                        + " Omitted requests are attributed to `" + properties.getSecurity().getDefaultUser()
                        + "`. Trusted because an upstream component is expected to have established it;"
                        + " this service does not authenticate it.");

        return new OpenAPI()
                .info(new Info()
                        .title("Narrative Document Service API")
                        .version(build == null ? "development" : build.getVersion())
                        .description(DESCRIPTION)
                        .license(new License().name("Proprietary")))
                .components(new Components().addSecuritySchemes(IDENTITY_SCHEME, identity))
                // Applied document-wide rather than per operation: reads are attributed too, since a read that
                // fails is still a request someone made.
                .addSecurityItem(new SecurityRequirement().addList(IDENTITY_SCHEME));
    }

    /**
     * Gives every operation the two failure responses they all share, and gives every failure response the one
     * error body they all return.
     *
     * <p>An operation that already documents a status keeps its own wording &mdash; the customiser fills gaps, it
     * does not overwrite deliberate annotations. The second pass exists so that a {@code 404} or {@code 409}
     * annotated on a controller can be written as {@code content = @Content}, which suppresses springdoc's
     * assumption that a failure returns the method's return type, without every such annotation then having to
     * restate the error schema.</p>
     *
     * @return a customiser applied after the operations have been generated from the controllers
     */
    @Bean
    public OpenApiCustomiser commonErrorResponses() {
        return openApi -> {
            registerErrorSchema(openApi);

            for (PathItem path : openApi.getPaths().values()) {
                for (Operation operation : path.readOperations()) {
                    ApiResponses responses = operation.getResponses();
                    if (responses == null) {
                        continue;
                    }
                    addIfAbsent(responses, "400",
                            "Malformed request, or a field that failed validation. `fieldErrors` names each"
                            + " rejected field.");
                    addIfAbsent(responses, "500",
                            "Unexpected failure. The body carries a `reference` token that matches the logged"
                            + " stack trace; quote it when reporting the fault.");

                    for (Map.Entry<String, ApiResponse> response : responses.entrySet()) {
                        if (isFailure(response.getKey()) && isContentless(response.getValue())) {
                            response.getValue().setContent(errorContent());
                        }
                    }
                }
            }
        };
    }

    /**
     * Puts {@link ApiErrorResponse} and its nested types into {@code components/schemas}.
     *
     * <p>Necessary because the responses above are attached after springdoc has finished scanning: a schema is
     * registered as a side effect of an operation referencing it, and nothing in the generated operations
     * references the error type. Without this the specification would contain dangling {@code $ref}s.</p>
     */
    private void registerErrorSchema(OpenAPI openApi) {
        if (openApi.getComponents() == null) {
            openApi.components(new Components());
        }
        Map<String, Schema> resolved = ModelConverters.getInstance().readAll(ApiErrorResponse.class);
        for (Map.Entry<String, Schema> entry : resolved.entrySet()) {
            if (openApi.getComponents().getSchemas() == null
                    || !openApi.getComponents().getSchemas().containsKey(entry.getKey())) {
                openApi.getComponents().addSchemas(entry.getKey(), entry.getValue());
            }
        }
    }

    private void addIfAbsent(ApiResponses responses, String status, String description) {
        if (responses.containsKey(status)) {
            return;
        }
        responses.addApiResponse(status, new ApiResponse()
                .description(description)
                .content(errorContent()));
    }

    private Content errorContent() {
        return new Content().addMediaType(
                org.springframework.http.MediaType.APPLICATION_JSON_VALUE,
                new MediaType().schema(new Schema<>().$ref(ERROR_SCHEMA_REF)));
    }

    private boolean isFailure(String status) {
        return status != null && (status.startsWith("4") || status.startsWith("5"));
    }

    private boolean isContentless(ApiResponse response) {
        return response.getContent() == null || response.getContent().isEmpty();
    }
}
