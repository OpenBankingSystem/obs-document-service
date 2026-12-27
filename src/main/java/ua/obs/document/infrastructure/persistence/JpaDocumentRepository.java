package ua.obs.document.infrastructure.persistence;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;
import ua.obs.document.domain.*;

@Repository
public class JpaDocumentRepository implements DocumentRepository {
    private final SpringDocumentRepository repository;
    public JpaDocumentRepository(SpringDocumentRepository repository) { this.repository = repository; }
    @Override public Optional<LoanDocument> find(UUID clientId, UUID id) { return repository.findByClientIdAndId(clientId, id).map(DocumentEntity::domain); }
    @Override public Optional<LoanDocument> findByIdempotencyKey(UUID clientId, String key) { return repository.findByClientIdAndIdempotencyKey(clientId, key).map(DocumentEntity::domain); }
    @Override public Optional<LoanDocument> findByApplication(UUID clientId, UUID applicationId, long revision) {
        return repository.findByClientIdAndApplicationIdAndApplicationRevision(clientId, applicationId, revision).map(DocumentEntity::domain);
    }
    @Override @Transactional
    public LoanDocument insert(LoanDocument document) { return repository.saveAndFlush(DocumentEntity.from(document)).domain(); }
    @Override @Transactional
    public LoanDocument attachSigning(UUID clientId, UUID documentId, SigningRegistration registration) {
        var entity = repository.lock(clientId, documentId).orElseThrow(() -> new DocumentProblem(404, "DOCUMENT_NOT_FOUND"));
        var attached = entity.domain().attach(registration);
        entity.signingRequestId = attached.signingRequestId(); entity.signingHash = attached.signingHash(); entity.signingContent = attached.signingContent();
        return repository.saveAndFlush(entity).domain();
    }
}
