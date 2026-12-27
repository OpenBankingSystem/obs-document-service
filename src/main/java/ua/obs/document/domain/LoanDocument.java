package ua.obs.document.domain;

import java.time.Instant;
import java.util.UUID;

/** Canonical bytes and all loan terms are immutable once generated. */
public record LoanDocument(UUID id, UUID clientId, UUID applicationId, long applicationRevision, UUID applicantUserId,
                           LoanType loanType, String templateCode, int templateVersion, byte[] content,
                           String contentHash, String fingerprint, String idempotencyKey, Instant createdAt, Instant expiresAt,
                           UUID signingRequestId, String signingHash, byte[] signingContent) {
    public LoanDocument {
        content = content.clone();
        signingContent = signingContent == null ? null : signingContent.clone();
    }
    @Override public byte[] content() { return content.clone(); }
    @Override public byte[] signingContent() { return signingContent == null ? null : signingContent.clone(); }
    public boolean expired(Instant now) { return !now.isBefore(expiresAt); }
    public LoanDocument attach(SigningRegistration registration) {
        if (signingRequestId != null && (!signingRequestId.equals(registration.id())
                || !java.util.Objects.equals(signingHash, registration.signingHash())
                || !java.security.MessageDigest.isEqual(signingContent, registration.signedContent())))
            throw new DocumentProblem(409, "SIGNING_REQUEST_CONFLICT");
        return new LoanDocument(id, clientId, applicationId, applicationRevision, applicantUserId, loanType, templateCode,
                templateVersion, content, contentHash, fingerprint, idempotencyKey, createdAt, expiresAt,
                registration.id(), registration.signingHash(), registration.signedContent());
    }
}
