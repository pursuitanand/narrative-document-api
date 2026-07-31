package com.company.documents;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/**
 * Entry point of the Narrative Document Service (NDS).
 *
 * <p>The service owns two aggregates:</p>
 * <ul>
 *     <li><b>Document metadata</b> &mdash; the configuration formerly held in XML files, describing
 *         what a document type is, how it is rendered and how it is pre-filled.</li>
 *     <li><b>Narrative documents</b> &mdash; the authored JSON payloads, whose physical location is
 *         resolved from the metadata of their document type.</li>
 * </ul>
 */
@SpringBootApplication
@EnableTransactionManagement
@ConfigurationPropertiesScan
public class NarrativeDocumentServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(NarrativeDocumentServiceApplication.class, args);
    }
}
