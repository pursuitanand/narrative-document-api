package com.company.documents.service.impl;

import com.company.documents.config.NdsProperties;
import com.company.documents.entity.DocumentMetadata;
import com.company.documents.entity.enums.DocumentStatus;
import com.company.documents.entity.enums.ParameterType;
import com.company.documents.entity.enums.ServiceType;
import com.company.documents.entity.enums.TemplateType;
import com.company.documents.entity.enums.ValidationRuleType;
import com.company.documents.entity.json.PreFillConfig;
import com.company.documents.entity.json.PreFillInput;
import com.company.documents.entity.json.PreFillOutput;
import com.company.documents.entity.json.PreFillParameter;
import com.company.documents.entity.json.ValidationRule;
import com.company.documents.exception.DuplicateResourceException;
import com.company.documents.exception.InvalidStatusTransitionException;
import com.company.documents.exception.StaleVersionException;
import com.company.documents.exception.ValidationFailedException;
import com.company.documents.repository.DocumentMetadataRepository;
import com.company.documents.validation.PayloadRuleValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

/**
 * Tests the state- and configuration-dependent validation rules.
 *
 * <p>The coherence checks matter most: they are what stops a broken rule from being saved and then failing every
 * subsequent authoring request against that document type.</p>
 */
@ExtendWith(MockitoExtension.class)
class ValidationServiceImplTest {

    @Mock private DocumentMetadataRepository metadataRepository;

    private ValidationServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ValidationServiceImpl(metadataRepository, new PayloadRuleValidator(), new NdsProperties());
    }

    private DocumentMetadata metadata(PreFillConfig preFill, List<ValidationRule> rules) {
        return DocumentMetadata.builder()
                .documentType("CAREPLAN")
                .displayName("Care Plan")
                .category("Clinical")
                .templateType(TemplateType.NARRATIVE)
                .storageTarget("clinical_documents")
                .preFill(preFill)
                .validationRules(rules == null ? new ArrayList<ValidationRule>() : rules)
                .active(true)
                .build();
    }

    @Test
    @DisplayName("an existing document type, active or retired, is unavailable")
    void duplicateTypeRejected() {
        when(metadataRepository.existsByDocumentType("CAREPLAN")).thenReturn(true);

        assertThatThrownBy(() -> service.validateDocumentTypeAvailable("CAREPLAN"))
                .isInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("restored, not re-created");
    }

    @Test
    @DisplayName("a free key is available")
    void freeTypeAccepted() {
        when(metadataRepository.existsByDocumentType("NEWTYPE")).thenReturn(false);

        assertThatCode(() -> service.validateDocumentTypeAvailable("NEWTYPE")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("two parameters bound to the same request name are rejected")
    void duplicateRequestNameRejected() {
        PreFillConfig config = PreFillConfig.builder()
                .serviceType(ServiceType.REST)
                .serviceName("svc/get")
                .input(PreFillInput.builder()
                        .parameters(Arrays.asList(
                                PreFillParameter.builder().name("a").requestName("pId")
                                        .type(ParameterType.INTEGER).build(),
                                PreFillParameter.builder().name("b").requestName("pId")
                                        .type(ParameterType.STRING).build()))
                        .className("In").build())
                .output(PreFillOutput.builder().className("Out").getter("getData").build())
                .build();

        assertThatThrownBy(() -> service.validateMetadataCoherence(metadata(config, null)))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("1 field is invalid");
    }

    @Test
    @DisplayName("a non-positive pre-fill timeout is rejected")
    void invalidTimeoutRejected() {
        PreFillConfig config = PreFillConfig.builder()
                .serviceType(ServiceType.REST)
                .serviceName("svc/get")
                .timeoutMillis(0)
                .input(PreFillInput.builder().className("In").build())
                .output(PreFillOutput.builder().className("Out").getter("getData").build())
                .build();

        assertThatThrownBy(() -> service.validateMetadataCoherence(metadata(config, null)))
                .isInstanceOf(ValidationFailedException.class);
    }

    @Test
    @DisplayName("a rule that could never be evaluated is rejected when the configuration is written")
    void incoherentRulesRejected() {
        List<ValidationRule> rules = Arrays.asList(
                ValidationRule.builder().fieldPath("/a").ruleType(ValidationRuleType.PATTERN)
                        .value("[unclosed").build(),
                ValidationRule.builder().fieldPath("no-slash").ruleType(ValidationRuleType.MAX_LENGTH)
                        .value("abc").build(),
                ValidationRule.builder().fieldPath("/c").ruleType(ValidationRuleType.ALLOWED_VALUES)
                        .value("  ").build(),
                ValidationRule.builder().fieldPath("/d").ruleType(ValidationRuleType.MIN_VALUE)
                        .value("not-a-number").build());

        assertThatThrownBy(() -> service.validateMetadataCoherence(metadata(null, rules)))
                .isInstanceOf(ValidationFailedException.class)
                .satisfies(thrown -> assertThat(((ValidationFailedException) thrown).getFailures())
                        .as("every incoherent rule is reported, including both problems on one rule")
                        .hasSize(5));
    }

    @Test
    @DisplayName("a coherent configuration passes")
    void coherentConfigurationAccepted() {
        List<ValidationRule> rules = Arrays.asList(
                ValidationRule.builder().fieldPath("/a").ruleType(ValidationRuleType.REQUIRED).build(),
                ValidationRule.builder().fieldPath("/b").ruleType(ValidationRuleType.MAX_LENGTH)
                        .value("100").build(),
                ValidationRule.builder().fieldPath("/c").ruleType(ValidationRuleType.PATTERN)
                        .value("[A-Z]{2}").build());

        assertThatCode(() -> service.validateMetadataCoherence(metadata(null, rules)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("REQUIRED tolerates a leftover value so a rule can be retyped without clearing the field")
    void requiredIgnoresStrayValue() {
        List<ValidationRule> rules = java.util.Collections.singletonList(
                ValidationRule.builder().fieldPath("/a").ruleType(ValidationRuleType.REQUIRED)
                        .value("500").build());

        assertThatCode(() -> service.validateMetadataCoherence(metadata(null, rules)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a retired type cannot be authored against")
    void retiredTypeNotAuthorable() {
        DocumentMetadata retired = metadata(null, null);
        retired.setActive(false);

        assertThatThrownBy(() -> service.validateTypeIsAuthorable(retired))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("retired");
    }

    @Test
    @DisplayName("a display-only type cannot be authored against")
    void displayOnlyTypeNotAuthorable() {
        DocumentMetadata displayOnly = metadata(null, null);
        displayOnly.setDisplayOnly(true);

        assertThatThrownBy(() -> service.validateTypeIsAuthorable(displayOnly))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("display-only");
    }

    @Test
    @DisplayName("a payload over the configured limit is rejected")
    void oversizePayloadRejected() {
        NdsProperties properties = new NdsProperties();
        properties.getNarrative().setMaxPayloadBytes(1024);
        ValidationServiceImpl bounded =
                new ValidationServiceImpl(metadataRepository, new PayloadRuleValidator(), properties);

        StringBuilder large = new StringBuilder();
        for (int i = 0; i < 2000; i++) {
            large.append('x');
        }

        assertThatThrownBy(() -> bounded.validatePayloadSize(large.toString()))
                .isInstanceOf(ValidationFailedException.class)
                .hasMessageContaining("exceeds the limit");

        assertThatCode(() -> bounded.validatePayloadSize("{\"a\":1}")).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("forbidden transitions are refused with both states named")
    void invalidTransitionRejected() {
        assertThatThrownBy(() -> service.validateTransition("doc-1", DocumentStatus.VERIFIED, DocumentStatus.DRAFT))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("VERIFIED")
                .hasMessageContaining("DRAFT");

        assertThatCode(() -> service.validateTransition("doc-1", DocumentStatus.DRAFT, DocumentStatus.VERIFIED))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a locked document cannot be edited")
    void notEditableRejected() {
        assertThatThrownBy(() -> service.validateEditable("doc-1", DocumentStatus.VERIFIED))
                .isInstanceOf(InvalidStatusTransitionException.class)
                .hasMessageContaining("locked");
    }

    @Test
    @DisplayName("a null expectedVersion skips the check, which only the draft path relies on")
    void nullExpectedVersionSkipsCheck() {
        assertThatCode(() -> service.validateVersion("document doc-1", null, 7L))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a mismatched expectedVersion reports both revisions")
    void versionMismatchRejected() {
        assertThatThrownBy(() -> service.validateVersion("document doc-1", 3L, 7L))
                .isInstanceOf(StaleVersionException.class)
                .hasMessageContaining("expected version 3")
                .hasMessageContaining("current version is 7");
    }
}
