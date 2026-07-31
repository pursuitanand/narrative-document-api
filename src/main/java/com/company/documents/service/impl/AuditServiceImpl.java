package com.company.documents.service.impl;

import com.company.documents.audit.AuditEvent;
import com.company.documents.audit.JsonDiffCalculator;
import com.company.documents.dto.audit.AuditHistoryCriteria;
import com.company.documents.dto.audit.DocumentAuditResponse;
import com.company.documents.dto.audit.DocumentVersionDiffResponse;
import com.company.documents.dto.audit.DocumentVersionResponse;
import com.company.documents.dto.audit.FieldChange;
import com.company.documents.dto.common.PageResponse;
import com.company.documents.entity.DocumentAudit;
import com.company.documents.entity.NarrativeDocument;
import com.company.documents.exception.ResourceNotFoundException;
import com.company.documents.mapper.DocumentAuditMapper;
import com.company.documents.repository.DocumentAuditRepository;
import com.company.documents.repository.NarrativeDocumentRepository;
import com.company.documents.service.AuditService;
import com.company.documents.util.JsonUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.function.Function;

/**
 * Records and serves document history.
 *
 * <h2>Recording joins the caller's transaction, by force</h2>
 * <p>{@link #record} declares {@link Propagation#MANDATORY}. Calling it outside a transaction throws rather than
 * committing an audit entry on its own, which makes the central guarantee structural: a document change and its
 * history entry are one atomic unit. The tempting alternatives &mdash; {@code REQUIRES_NEW}, or an
 * {@code @Async} listener &mdash; would both allow a committed change with no record of it, and an audit trail that
 * is usually right is not an audit trail.</p>
 *
 * <h2>What gets logged</h2>
 * <p>Every recorded action produces one INFO line naming the document, action, revision and actor. Snapshots are
 * never logged: the audit table is the place clinical content is retained, under database access control, and copying
 * it into a log file would put it somewhere with entirely different retention and access rules.</p>
 */
@Slf4j
@Service
public class AuditServiceImpl implements AuditService {

    private final DocumentAuditRepository auditRepository;
    private final NarrativeDocumentRepository documentRepository;
    private final DocumentAuditMapper auditMapper;
    private final JsonDiffCalculator diffCalculator;

    public AuditServiceImpl(DocumentAuditRepository auditRepository,
                            NarrativeDocumentRepository documentRepository,
                            DocumentAuditMapper auditMapper,
                            JsonDiffCalculator diffCalculator) {
        this.auditRepository = auditRepository;
        this.documentRepository = documentRepository;
        this.auditMapper = auditMapper;
        this.diffCalculator = diffCalculator;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditEvent event) {
        NarrativeDocument document = event.getDocument();

        DocumentAudit entry = DocumentAudit.builder()
                .documentId(document.getId())
                .documentType(document.getDocumentType())
                // Read from the document rather than passed in, so a recorded revision cannot disagree with the row
                // that was just written.
                .revision(document.getRevision())
                .status(document.getStatus())
                .action(event.getAction())
                .modifiedBy(event.getActor())
                .oldJson(event.getOldJson())
                .newJson(event.getNewJson())
                .comments(event.getComments())
                .build();

        auditRepository.save(entry);

        log.info("Audit: document={} action={} revision={} status={} actor={}",
                document.getId(), event.getAction(), document.getRevision(),
                document.getStatus(), event.getActor());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<DocumentAuditResponse> getHistory(String documentId, AuditHistoryCriteria criteria) {
        requireDocumentExists(documentId);

        // Sort is fixed rather than taken from the request: revision ordering is what the composite index supports,
        // and it is the only ordering that is unambiguous when two entries share a timestamp.
        Page<DocumentAudit> page = auditRepository.findByDocumentIdOrderByRevisionDesc(
                documentId, criteria.toPageable(Sort.unsorted()));

        log.debug("Served {} history entries for document {}", page.getNumberOfElements(), documentId);
        return PageResponse.from(page, new Function<DocumentAudit, DocumentAuditResponse>() {
            @Override
            public DocumentAuditResponse apply(DocumentAudit entry) {
                return auditMapper.toResponse(entry);
            }
        });
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentVersionResponse getVersion(String documentId, long revision) {
        requireDocumentExists(documentId);
        return auditMapper.toVersionResponse(requireEntry(documentId, revision));
    }

    @Override
    @Transactional(readOnly = true)
    public DocumentVersionDiffResponse compare(String documentId, long fromRevision, long toRevision) {
        requireDocumentExists(documentId);

        // Normalised so a caller who passes the pair the wrong way round gets the same comparison rather than an
        // inverted one that would read as though every addition were a deletion.
        long older = Math.min(fromRevision, toRevision);
        long newer = Math.max(fromRevision, toRevision);

        DocumentAudit olderEntry = requireEntry(documentId, older);
        DocumentAudit newerEntry = requireEntry(documentId, newer);

        List<FieldChange> changes = diffCalculator.diff(
                JsonUtils.readTree(olderEntry.getNewJson()),
                JsonUtils.readTree(newerEntry.getNewJson()));

        log.debug("Compared document {} revisions {} -> {}: {} change(s)",
                documentId, older, newer, changes.size());

        return DocumentVersionDiffResponse.builder()
                .documentId(documentId)
                .fromRevision(older)
                .toRevision(newer)
                .changedBy(newerEntry.getModifiedBy())
                .changes(changes)
                .changeCount(changes.size())
                .build();
    }

    /**
     * Confirms the document exists before serving history for it.
     *
     * <p>Uses {@code existsById}, which sees soft-deleted documents on purpose: the history of a deleted document is
     * exactly what someone investigating a deletion needs, so hiding it would defeat the audit trail. What must not
     * happen is returning an empty history for an identifier that was never a document &mdash; "no history" and "no
     * such document" are different answers.</p>
     *
     * @param documentId identifier to check
     * @throws ResourceNotFoundException when no such document exists
     */
    private void requireDocumentExists(String documentId) {
        if (!documentRepository.existsById(documentId)) {
            throw ResourceNotFoundException.document(documentId);
        }
    }

    private DocumentAudit requireEntry(String documentId, long revision) {
        return auditRepository
                .findFirstByDocumentIdAndRevisionOrderByAuditIdDesc(documentId, revision)
                .orElseThrow(() -> ResourceNotFoundException.revision(documentId, revision));
    }
}
