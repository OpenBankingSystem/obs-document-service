package ua.obs.document.domain;

import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository {
    Optional<LoanDocument> find(UUID clientId, UUID id);
    Optional<LoanDocument> findByIdempotencyKey(UUID clientId, String key);
    Optional<LoanDocument> findByApplication(UUID clientId, UUID applicationId, long revision);
    LoanDocument insert(LoanDocument document);
    LoanDocument attachSigning(UUID clientId, UUID documentId, SigningRegistration registration);
}
