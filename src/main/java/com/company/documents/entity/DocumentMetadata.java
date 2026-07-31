package com.company.documents.entity;

import com.company.documents.config.PreFillConfigConverter;
import com.company.documents.config.ValidationRuleListConverter;
import com.company.documents.entity.enums.TemplateType;
import com.company.documents.entity.json.PreFillConfig;
import com.company.documents.entity.json.ValidationRule;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import javax.persistence.Column;
import javax.persistence.Convert;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;
import java.util.ArrayList;
import java.util.List;

/**
 * Configuration of one document type &mdash; the replacement for a single {@code <documentMetaData>}
 * element in the legacy XML.
 *
 * <h2>Why this is a hybrid row, not one JSON blob</h2>
 * <p>The fields the API filters on ({@code documentType}, {@code category}, {@code templateType}) are
 * real columns, so filtering is an index lookup rather than a JSON scan. The pre-fill configuration and
 * the validation rules are nested, provider-specific, always read as a whole and never filtered on, so
 * they are stored as JSON. This keeps the schema stable while the configuration shape evolves.</p>
 *
 * <h2>Deletion</h2>
 * <p>Deletes are soft ({@link #active} {@code = false}). {@code document_type} stays globally unique
 * even for inactive rows: narrative documents reference their type by name, so re-using a retired type
 * name for a different configuration would silently re-interpret historical documents. Retired types
 * are restored, never re-created.</p>
 */
@Entity
@Table(name = "document_metadata")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString(of = {"id", "documentType", "category", "templateType", "active"})
public class DocumentMetadata extends AuditableEntity {

    /** Surrogate key. The stable business key is {@link #documentType}. */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    /**
     * Business key, upper-case, unique across active and retired rows
     * (legacy: {@code <documentType>}, for example {@code FAMILYPLANFRE}).
     */
    @Column(name = "document_type", nullable = false, unique = true, length = 64)
    private String documentType;

    /** Label shown to end users (legacy: {@code <documentDisplayName>}). */
    @Column(name = "display_name", nullable = false, length = 255)
    private String displayName;

    /** Grouping used by the document picker (legacy: {@code <documentCategory>}). */
    @Column(name = "category", nullable = false, length = 64)
    private String category;

    /** Rendering strategy (legacy: {@code <templateType>}). */
    @Enumerated(EnumType.STRING)
    @Column(name = "template_type", nullable = false, length = 32)
    private TemplateType templateType;

    /** Whether the rendered document carries a footer (legacy: {@code <hasFooter>}). */
    @Column(name = "has_footer", nullable = false)
    private boolean hasFooter;

    /** Whether the document is read-only for end users (legacy: {@code <displayOnly>}). */
    @Column(name = "display_only", nullable = false)
    private boolean displayOnly;

    /**
     * Logical destination for narratives of this type, resolved by
     * {@code DocumentStorageService} (today a database table name, later an S3 or Azure Blob prefix).
     * This is the single place that decides <em>where</em> a document of this type lives.
     */
    @Column(name = "storage_target", nullable = false, length = 128)
    private String storageTarget;

    /** Pre-fill provider configuration; {@code null} for document types that are authored from blank. */
    @Convert(converter = PreFillConfigConverter.class)
    @Column(name = "prefill_json")
    private PreFillConfig preFill;

    /** Configured payload constraints; never {@code null}, possibly empty. */
    @Convert(converter = ValidationRuleListConverter.class)
    @Column(name = "validation_rules_json")
    @Builder.Default
    private List<ValidationRule> validationRules = new ArrayList<ValidationRule>();

    /** {@code false} once soft deleted. */
    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = true;

    /**
     * @return {@code true} when this document type is configured to pre-fill new narratives
     */
    public boolean hasPreFill() {
        return preFill != null;
    }
}
