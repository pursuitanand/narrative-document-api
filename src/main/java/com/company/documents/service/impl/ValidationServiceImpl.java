package com.company.documents.service.impl;

import com.company.documents.config.NdsProperties;
import com.company.documents.entity.DocumentMetadata;
import com.company.documents.entity.enums.DocumentStatus;
import com.company.documents.entity.json.PreFillConfig;
import com.company.documents.entity.json.PreFillParameter;
import com.company.documents.entity.json.ValidationRule;
import com.company.documents.exception.DuplicateResourceException;
import com.company.documents.exception.InvalidStatusTransitionException;
import com.company.documents.exception.StaleVersionException;
import com.company.documents.exception.ValidationFailedException;
import com.company.documents.repository.DocumentMetadataRepository;
import com.company.documents.service.ValidationService;
import com.company.documents.validation.PayloadRuleValidator;
import com.company.documents.validation.ValidationFailure;
import com.company.documents.validation.ValidationMode;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Business validation that needs state or configuration to decide.
 *
 * <p>Every failure is logged at WARN with the reason and never the value, so a spike in rejections is visible in
 * operations without the log becoming a second, unaudited copy of clinical content.</p>
 */
@Slf4j
@Service
public class ValidationServiceImpl implements ValidationService {

    private final DocumentMetadataRepository metadataRepository;
    private final PayloadRuleValidator ruleValidator;
    private final NdsProperties properties;

    public ValidationServiceImpl(DocumentMetadataRepository metadataRepository,
                                 PayloadRuleValidator ruleValidator,
                                 NdsProperties properties) {
        this.metadataRepository = metadataRepository;
        this.ruleValidator = ruleValidator;
        this.properties = properties;
    }

    @Override
    @Transactional(readOnly = true)
    public void validateDocumentTypeAvailable(String documentType) {
        if (metadataRepository.existsByDocumentType(documentType)) {
            log.warn("Rejected metadata create: document type {} already exists", documentType);
            throw DuplicateResourceException.documentType(documentType);
        }
    }

    @Override
    public void validateMetadataCoherence(DocumentMetadata metadata) {
        List<ValidationFailure> failures = new ArrayList<ValidationFailure>();

        validatePreFillCoherence(metadata.getPreFill(), failures);
        validateRuleCoherence(metadata.getValidationRules(), failures);

        if (!failures.isEmpty()) {
            log.warn("Rejected metadata for type {}: {} incoherent field(s)",
                    metadata.getDocumentType(), failures.size());
            throw ValidationFailedException.of(failures);
        }
    }

    @Override
    public void validateTypeIsAuthorable(DocumentMetadata metadata) {
        if (!metadata.isActive()) {
            log.warn("Rejected authoring against retired document type {}", metadata.getDocumentType());
            throw ValidationFailedException.single("documentType",
                    "Document type " + metadata.getDocumentType()
                            + " is retired and cannot be used for new documents");
        }
        if (metadata.isDisplayOnly()) {
            log.warn("Rejected authoring against display-only document type {}", metadata.getDocumentType());
            throw ValidationFailedException.single("documentType",
                    "Document type " + metadata.getDocumentType()
                            + " is display-only and cannot have documents authored against it");
        }
    }

    @Override
    public void validatePayload(DocumentMetadata metadata, JsonNode payload, ValidationMode mode) {
        List<ValidationFailure> failures =
                ruleValidator.evaluate(metadata.getValidationRules(), payload, mode);
        if (!failures.isEmpty()) {
            log.warn("Rejected payload for type {} in {} mode: {} rule failure(s)",
                    metadata.getDocumentType(), mode, failures.size());
            throw ValidationFailedException.of(failures);
        }
    }

    @Override
    public void validatePayloadSize(String payloadJson) {
        int max = properties.getNarrative().getMaxPayloadBytes();
        int actual = payloadJson == null ? 0 : payloadJson.getBytes(StandardCharsets.UTF_8).length;
        if (actual > max) {
            log.warn("Rejected payload of {} bytes, limit is {}", actual, max);
            throw ValidationFailedException.single("payload",
                    "Payload is " + actual + " bytes, which exceeds the limit of " + max + " bytes");
        }
    }

    @Override
    public void validateTransition(String documentId, DocumentStatus from, DocumentStatus to) {
        if (!from.canTransitionTo(to)) {
            log.warn("Rejected transition of document {} from {} to {}", documentId, from, to);
            throw InvalidStatusTransitionException.of(documentId, from, to);
        }
    }

    @Override
    public void validateEditable(String documentId, DocumentStatus status) {
        if (!status.isEditable()) {
            log.warn("Rejected modification of document {} in status {}", documentId, status);
            throw InvalidStatusTransitionException.notEditable(documentId, status);
        }
    }

    @Override
    public void validateVersion(String resource, Long expectedVersion, Long actualVersion) {
        if (expectedVersion == null) {
            // Absent by design on the draft-save path; nothing to compare against.
            return;
        }
        if (!expectedVersion.equals(actualVersion)) {
            log.warn("Rejected change to {}: client held version {} but current is {}",
                    resource, expectedVersion, actualVersion);
            throw StaleVersionException.of(resource, expectedVersion, actualVersion);
        }
    }

    /**
     * Checks a pre-fill block for contradictions Bean Validation cannot see.
     *
     * @param preFill  configuration to check; {@code null} is valid and means "authored from blank"
     * @param failures accumulator
     */
    private void validatePreFillCoherence(PreFillConfig preFill, List<ValidationFailure> failures) {
        if (preFill == null) {
            return;
        }

        if (preFill.getTimeoutMillis() != null && preFill.getTimeoutMillis() <= 0) {
            failures.add(new ValidationFailure("preFill.timeoutMillis",
                    "timeout must be greater than zero when supplied"));
        }

        if (preFill.getInput() == null || preFill.getInput().getParameters() == null) {
            return;
        }

        // Two parameters bound to the same inbound request name means one silently wins. Which one depends on
        // iteration order, so the same configuration could behave differently after an unrelated edit.
        Set<String> requestNames = new HashSet<String>();
        Set<String> parameterNames = new HashSet<String>();
        for (PreFillParameter parameter : preFill.getInput().getParameters()) {
            if (parameter.getRequestName() != null && !requestNames.add(parameter.getRequestName())) {
                failures.add(new ValidationFailure("preFill.input.parameters",
                        "requestName " + parameter.getRequestName() + " is bound more than once"));
            }
            if (parameter.getName() != null && !parameterNames.add(parameter.getName())) {
                failures.add(new ValidationFailure("preFill.input.parameters",
                        "parameter name " + parameter.getName() + " is declared more than once"));
            }
        }
    }

    /**
     * Checks that every configured rule can actually be evaluated.
     *
     * <p>This is the check that keeps a broken rule from becoming a permanently failing authoring request: a rule
     * whose bound is not a number, or whose pattern does not compile, is rejected when the configuration is written
     * rather than when a clinician tries to save a document.</p>
     *
     * @param rules    rules to check; {@code null} or empty is valid
     * @param failures accumulator
     */
    private void validateRuleCoherence(List<ValidationRule> rules, List<ValidationFailure> failures) {
        if (rules == null || rules.isEmpty()) {
            return;
        }

        for (int i = 0; i < rules.size(); i++) {
            ValidationRule rule = rules.get(i);
            String field = "validationRules[" + i + "]";

            if (rule.getFieldPath() != null && !rule.getFieldPath().startsWith("/")) {
                failures.add(new ValidationFailure(field + ".fieldPath",
                        "must be a JSON pointer beginning with '/'"));
            }

            if (rule.getRuleType() == null) {
                continue;
            }

            switch (rule.getRuleType()) {
                case REQUIRED:
                    // Takes no argument; a supplied value is ignored rather than rejected, so that a rule can be
                    // retyped from MAX_LENGTH to REQUIRED without having to clear the field first.
                    break;
                case MAX_LENGTH:
                case MIN_LENGTH:
                    requireInteger(rule, field, failures);
                    break;
                case MIN_VALUE:
                case MAX_VALUE:
                    requireDecimal(rule, field, failures);
                    break;
                case PATTERN:
                    requireCompilablePattern(rule, field, failures);
                    break;
                case ALLOWED_VALUES:
                    if (isBlank(rule.getValue())) {
                        failures.add(new ValidationFailure(field + ".value",
                                "ALLOWED_VALUES requires a comma-separated list of options"));
                    }
                    break;
                default:
                    failures.add(new ValidationFailure(field + ".ruleType",
                            "rule type " + rule.getRuleType() + " is not supported"));
            }
        }
    }

    private void requireInteger(ValidationRule rule, String field, List<ValidationFailure> failures) {
        if (isBlank(rule.getValue())) {
            failures.add(new ValidationFailure(field + ".value",
                    rule.getRuleType() + " requires a numeric value"));
            return;
        }
        try {
            int limit = Integer.parseInt(rule.getValue().trim());
            if (limit < 0) {
                failures.add(new ValidationFailure(field + ".value", "length limit must not be negative"));
            }
        } catch (NumberFormatException e) {
            failures.add(new ValidationFailure(field + ".value",
                    rule.getRuleType() + " requires a whole number"));
        }
    }

    private void requireDecimal(ValidationRule rule, String field, List<ValidationFailure> failures) {
        if (isBlank(rule.getValue())) {
            failures.add(new ValidationFailure(field + ".value",
                    rule.getRuleType() + " requires a numeric value"));
            return;
        }
        try {
            new BigDecimal(rule.getValue().trim());
        } catch (NumberFormatException e) {
            failures.add(new ValidationFailure(field + ".value",
                    rule.getRuleType() + " requires a number"));
        }
    }

    private void requireCompilablePattern(ValidationRule rule, String field,
                                          List<ValidationFailure> failures) {
        if (isBlank(rule.getValue())) {
            failures.add(new ValidationFailure(field + ".value",
                    "PATTERN requires a regular expression"));
            return;
        }
        try {
            Pattern.compile(rule.getValue());
        } catch (PatternSyntaxException e) {
            failures.add(new ValidationFailure(field + ".value",
                    "regular expression does not compile"));
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}
