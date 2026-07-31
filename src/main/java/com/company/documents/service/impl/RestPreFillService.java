package com.company.documents.service.impl;

import com.company.documents.config.NdsProperties;
import com.company.documents.entity.DocumentMetadata;
import com.company.documents.entity.enums.ParameterType;
import com.company.documents.entity.enums.ServiceType;
import com.company.documents.entity.json.PreFillConfig;
import com.company.documents.entity.json.PreFillOutput;
import com.company.documents.entity.json.PreFillParameter;
import com.company.documents.exception.PreFillException;
import com.company.documents.service.PreFillService;
import com.company.documents.util.JsonUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Fetches initial narrative content from a REST pre-fill provider.
 *
 * <h2>How the legacy configuration is reinterpreted</h2>
 * <p>The XML described an in-process reflective call: construct {@code REST00SI}, invoke a setter per parameter, call
 * the service, then call {@code getPrefillData()} on {@code REST00SO}. That is why adding a document type required a
 * code release &mdash; the configuration named Java members that had to exist on the classpath.</p>
 *
 * <p>The same fields now describe a JSON exchange, and nothing is reflected:</p>
 * <table border="1">
 *   <caption>Legacy attribute to current behaviour</caption>
 *   <tr><th>Legacy</th><th>Now</th></tr>
 *   <tr><td>{@code inputClass/@name}</td>
 *       <td>Documentation only. Recorded so a migrated configuration is traceable to its origin; never loaded.</td></tr>
 *   <tr><td>{@code parameter/@setMethod}</td>
 *       <td>Ignored. The request body field is the parameter's {@code name}.</td></tr>
 *   <tr><td>{@code parameter/@requestName}</td>
 *       <td>The key callers supply the value under.</td></tr>
 *   <tr><td>{@code parameter/@type}</td>
 *       <td>Coerced and validated before the call, so a bad value fails here rather than inside the provider.</td></tr>
 *   <tr><td>{@code prefillData/@getMethod}</td>
 *       <td>Read as a JSON property: {@code getPrefillData} addresses {@code prefillData} in the response.</td></tr>
 * </table>
 *
 * <p>Registering a new provider is therefore a metadata write, which was the point of the migration.</p>
 *
 * <h2>Failing loudly</h2>
 * <p>Every failure path throws. Returning an empty payload when a provider is unreachable would hand a clinician a
 * blank document that looks legitimately empty &mdash; the failure mode least likely to be noticed and most likely to
 * matter. The provider is called before anything is persisted, so a failure leaves nothing behind.</p>
 */
@Slf4j
@Service
public class RestPreFillService implements PreFillService {

    private final RestTemplate restTemplate;
    private final NdsProperties properties;

    public RestPreFillService(RestTemplate preFillRestTemplate, NdsProperties properties) {
        this.restTemplate = preFillRestTemplate;
        this.properties = properties;
    }

    @Override
    public JsonNode fetchInitialPayload(DocumentMetadata metadata, Map<String, String> requestParameters) {
        PreFillConfig config = metadata.getPreFill();
        if (config == null) {
            throw PreFillException.notConfigured(metadata.getDocumentType());
        }
        if (config.getServiceType() != ServiceType.REST) {
            // SOAP and LOCAL exist in the enum because legacy configuration contains them and must be migratable
            // without loss. Neither has an adapter, and pretending otherwise would fail obscurely later.
            throw new PreFillException("Pre-fill service type " + config.getServiceType()
                    + " configured for type " + metadata.getDocumentType() + " is not supported; only REST is wired");
        }

        String baseUrl = properties.getPrefill().getBaseUrl();
        if (baseUrl == null || baseUrl.trim().isEmpty()) {
            throw new PreFillException("No pre-fill gateway is configured (nds.prefill.base-url), so document type "
                    + metadata.getDocumentType() + " cannot be pre-filled; supply the payload explicitly instead");
        }

        ObjectNode requestBody = buildRequestBody(config, requestParameters, metadata.getDocumentType());
        String url = join(baseUrl, config.getServiceName());

        JsonNode response;
        try {
            log.debug("Calling pre-fill provider {} for type {}", url, metadata.getDocumentType());
            response = restTemplate.postForObject(url, requestBody, JsonNode.class);
        } catch (RestClientException e) {
            // The provider's own message can be long and may quote request content, so only its class and a short
            // reason are logged and reported.
            log.warn("Pre-fill provider {} failed for type {}: {}",
                    url, metadata.getDocumentType(), e.getClass().getSimpleName());
            throw new PreFillException("Pre-fill provider " + config.getServiceName()
                    + " failed for document type " + metadata.getDocumentType(), e);
        }

        if (response == null) {
            throw new PreFillException("Pre-fill provider " + config.getServiceName()
                    + " returned an empty response for document type " + metadata.getDocumentType());
        }

        JsonNode payload = extractPayload(response, config.getOutput(), metadata.getDocumentType());
        log.info("Pre-filled new document of type {} from provider {}",
                metadata.getDocumentType(), config.getServiceName());
        return payload;
    }

    /**
     * Binds caller-supplied values onto the configured input parameters.
     *
     * @param config            pre-fill configuration
     * @param requestParameters values keyed by configured request name; may be {@code null}
     * @param documentType      for messages
     * @return the provider request body
     * @throws PreFillException when a required parameter is absent, or a supplied value does not fit its declared type
     */
    private ObjectNode buildRequestBody(PreFillConfig config, Map<String, String> requestParameters,
                                        String documentType) {
        ObjectNode body = JsonUtils.mapper().createObjectNode();
        List<PreFillParameter> parameters = config.getInput() == null || config.getInput().getParameters() == null
                ? Collections.<PreFillParameter>emptyList()
                : config.getInput().getParameters();

        Map<String, String> supplied = requestParameters == null
                ? Collections.<String, String>emptyMap()
                : requestParameters;

        for (PreFillParameter parameter : parameters) {
            String raw = supplied.get(parameter.getRequestName());
            if (raw == null || raw.trim().isEmpty()) {
                if (parameter.isRequired()) {
                    throw new PreFillException("Pre-fill parameter " + parameter.getRequestName()
                            + " is required for document type " + documentType);
                }
                continue;
            }
            bind(body, parameter, raw.trim(), documentType);
        }
        return body;
    }

    /**
     * Coerces one value to its declared type and writes it to the request body.
     *
     * <p>Coercion happens here rather than being left to the provider so that a malformed identifier is reported as a
     * pre-fill parameter problem, naming the parameter, instead of surfacing as an opaque {@code 400} from an upstream
     * service. The offending value is never included in the message: it is caller-supplied data.</p>
     */
    private void bind(ObjectNode body, PreFillParameter parameter, String raw, String documentType) {
        String field = parameter.getName();
        ParameterType type = parameter.getType() == null ? ParameterType.STRING : parameter.getType();
        try {
            switch (type) {
                case INTEGER:
                    body.put(field, Integer.valueOf(raw));
                    return;
                case LONG:
                    body.put(field, Long.valueOf(raw));
                    return;
                case DECIMAL:
                    body.put(field, new BigDecimal(raw));
                    return;
                case BOOLEAN:
                    if (!"true".equalsIgnoreCase(raw) && !"false".equalsIgnoreCase(raw)) {
                        // Boolean.parseBoolean maps anything unrecognised to false, which would silently invert the
                        // caller's intent. Rejecting is the only safe reading.
                        throw new NumberFormatException("not a boolean");
                    }
                    body.put(field, Boolean.parseBoolean(raw));
                    return;
                case DATE:
                    body.put(field, LocalDate.parse(raw).toString());
                    return;
                case DATETIME:
                    body.put(field, LocalDateTime.parse(raw).toString());
                    return;
                case STRING:
                default:
                    body.put(field, raw);
            }
        } catch (NumberFormatException | DateTimeParseException e) {
            throw new PreFillException("Pre-fill parameter " + parameter.getRequestName()
                    + " for document type " + documentType + " is not a valid " + type);
        }
    }

    /**
     * Locates the payload inside a provider response.
     *
     * @param response     provider response
     * @param output       configured response contract
     * @param documentType for messages
     * @return the payload node
     * @throws PreFillException when the configured location holds nothing
     */
    private JsonNode extractPayload(JsonNode response, PreFillOutput output, String documentType) {
        if (output == null || output.getGetter() == null) {
            throw new PreFillException("Document type " + documentType
                    + " has no pre-fill output mapping configured");
        }

        String property = propertyNameOf(output.getGetter());
        JsonNode payload = response.get(property);

        if (payload == null || payload.isNull()) {
            throw new PreFillException("Pre-fill response for document type " + documentType
                    + " does not contain the configured payload property '" + property + "'");
        }

        if (output.getPayloadPointer() != null && !output.getPayloadPointer().trim().isEmpty()) {
            payload = payload.at(output.getPayloadPointer());
            if (payload.isMissingNode() || payload.isNull()) {
                throw new PreFillException("Pre-fill response for document type " + documentType
                        + " has nothing at the configured pointer " + output.getPayloadPointer());
            }
        }
        return payload;
    }

    /**
     * Converts a legacy accessor name into the JSON property it now addresses.
     *
     * @param getter configured accessor, for example {@code getPrefillData}
     * @return the property name, for example {@code prefillData}; a value that is not in accessor form is used as-is,
     *         so a configuration written for the JSON API directly does not have to be dressed up as a Java getter
     */
    private String propertyNameOf(String getter) {
        String name = getter.trim();
        if (name.startsWith("get") && name.length() > 3) {
            name = name.substring(3);
        } else if (name.startsWith("is") && name.length() > 2) {
            name = name.substring(2);
        } else {
            return name;
        }
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    private String join(String baseUrl, String serviceName) {
        String root = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        String path = serviceName == null ? "" : serviceName;
        return path.startsWith("/") ? root + path : root + "/" + path;
    }
}
