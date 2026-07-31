-- =====================================================================================
-- Local development seed data. Loaded only when the "local" profile is active, because
-- spring.flyway.locations includes classpath:db/seed there and nowhere else.
--
-- Version 100 leaves 2..99 free for real schema migrations, so seed data can never sit
-- between two structural migrations.
--
-- Row 1 is the legacy FAMILYPLANFRE XML configuration from the requirements, expressed in
-- the new JSON model - a worked example of the migration this service replaces.
-- =====================================================================================

INSERT INTO document_metadata (
    document_type, display_name, category, template_type, has_footer, display_only,
    storage_target, prefill_json, validation_rules_json, active,
    created_by, created_date, modified_date, version
) VALUES (
    'FAMILYPLANFRE',
    'Family Plan',
    'Family',
    'NARRATIVE',
    TRUE,
    FALSE,
    'family_plan_documents',
    '{"serviceType":"REST","serviceName":"familyplan/getFamilyPlanDetail","input":{"className":"org.prs.impact.xmlstruct.inputstructs.REST00SI","parameters":[{"name":"idFamilyPlanEvent","requestName":"pFamilyPlanEvent","type":"INTEGER","required":true,"setMethod":"setIdFamilyPlanEvent"}]},"output":{"className":"org.prs.impact.xmlstruct.outputstructs.REST00SO","getter":"getPrefillData"}}',
    '[{"fieldPath":"/sections/0/body","ruleType":"REQUIRED","message":"Narrative body must be completed before verification","verifyOnly":true},{"fieldPath":"/sections/0/body","ruleType":"MAX_LENGTH","value":"20000","message":"Narrative body exceeds the permitted length","verifyOnly":false}]',
    TRUE,
    'SYSTEM',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
);

-- Row 2 has no pre-fill provider: authored from blank, and useful for exercising the
-- category / templateType filters on GET /api/document-metadata.
INSERT INTO document_metadata (
    document_type, display_name, category, template_type, has_footer, display_only,
    storage_target, prefill_json, validation_rules_json, active,
    created_by, created_date, modified_date, version
) VALUES (
    'PROGRESSNOTE',
    'Progress Note',
    'Clinical',
    'NARRATIVE',
    FALSE,
    FALSE,
    'clinical_documents',
    NULL,
    NULL,
    TRUE,
    'SYSTEM',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
);

-- Row 3 is display-only: exercises the rule that a read-only document type cannot be authored.
INSERT INTO document_metadata (
    document_type, display_name, category, template_type, has_footer, display_only,
    storage_target, prefill_json, validation_rules_json, active,
    created_by, created_date, modified_date, version
) VALUES (
    'DISCHARGESUMMARYRO',
    'Discharge Summary (read only)',
    'Clinical',
    'REPORT',
    TRUE,
    TRUE,
    'clinical_documents',
    NULL,
    NULL,
    TRUE,
    'SYSTEM',
    CURRENT_TIMESTAMP,
    CURRENT_TIMESTAMP,
    0
);
