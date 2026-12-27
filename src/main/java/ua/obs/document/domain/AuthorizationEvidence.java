package ua.obs.document.domain;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AuthorizationEvidence(UUID requestId, UUID clientId, String resourceType, String resourceId,
                                    long resourceRevision, String contentHash, String signingHash, String state,
                                    List<Signature> signatures, String signedContentBase64, boolean testSigning) {
    public AuthorizationEvidence { signatures = List.copyOf(signatures); }
    public record Signature(UUID userId, UUID keyId, String certificateBase64, String signatureBase64, Instant verifiedAt) {}
}
