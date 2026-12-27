package ua.obs.document.application;

import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import ua.obs.document.domain.AuthorizationEvidence;
import ua.obs.document.domain.LoanDocument;
import ua.obs.document.domain.LoanType;

public record DocumentView(UUID id, UUID clientId, UUID applicationId, long applicationRevision, LoanType loanType,
                           String contentHash, UUID signingRequestId, String state, String templateCode, int templateVersion,
                           Instant createdAt, Instant expiresAt, String mediaType, String signingHash,
                           String signingContentBase64, AuthorizationEvidence authorizationEvidence) {
    static DocumentView of(LoanDocument document, Instant now, AuthorizationEvidence evidence) {
        String state = evidence != null ? "SIGNED" : document.expired(now) ? "EXPIRED"
                : document.signingRequestId() == null ? "GENERATED" : "SIGNING_PENDING";
        return new DocumentView(document.id(), document.clientId(), document.applicationId(), document.applicationRevision(),
                document.loanType(), document.contentHash(), document.signingRequestId(), state, document.templateCode(),
                document.templateVersion(), document.createdAt(), document.expiresAt(), "text/html; charset=UTF-8",
                document.signingHash(), document.signingContent() == null ? null : Base64.getEncoder().encodeToString(document.signingContent()), evidence);
    }
}
