package com.company.documents.service;

import com.company.documents.entity.DocumentMetadata;
import com.company.documents.exception.PreFillException;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.Map;

/**
 * Fetches initial narrative content from the provider configured on a document type.
 *
 * <h2>What the configuration means now</h2>
 * <p>The legacy XML named a Java input class, a setter per parameter, an output class and a getter, because the
 * caller reflectively constructed the provider's request object in-process. That coupling is the reason a new
 * document type needed a code release. Here the same configuration is data:
 * {@link com.company.documents.entity.json.PreFillConfig} names a service and describes its request and response
 * shape, and this service binds inbound request values to the declared parameters and extracts the payload from
 * the declared response location. Registering a new pre-fill provider becomes a metadata write.</p>
 *
 * <h2>Failure is not silent</h2>
 * <p>A provider that is unreachable, slow or returns an unusable response raises {@link PreFillException} rather
 * than yielding an empty document. Creating a blank narrative where a clinician expected populated content is the
 * failure mode most likely to go unnoticed until it matters, so it is deliberately impossible: the provider is
 * called before anything is persisted, and a failure leaves nothing behind.</p>
 */
public interface PreFillService {

    /**
     * Retrieves the initial content for a new document of the given type.
     *
     * @param metadata          configuration of the document type, which must carry a pre-fill block
     * @param requestParameters values for the configured input parameters, keyed by the {@code requestName} of
     *                          each {@link com.company.documents.entity.json.PreFillParameter}; may be
     *                          {@code null} when the provider needs none
     * @return the payload to seed the document with; never {@code null}
     * @throws PreFillException when the type has no provider configured, a required parameter is missing or
     *         uncoercible, the provider fails or times out, or its response does not contain the configured payload
     */
    JsonNode fetchInitialPayload(DocumentMetadata metadata, Map<String, String> requestParameters);
}
