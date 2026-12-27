package ua.obs.document.domain;

import java.time.Instant;
import java.util.UUID;

public record SigningRegistration(UUID id, UUID clientId, String resourceType, String resourceId, long resourceRevision,
                                  String contentHash, String signingHash, byte[] signedContent, String state,
                                  Instant expiresAt, boolean testSigning) {
    public SigningRegistration { signedContent = signedContent.clone(); }
    @Override public byte[] signedContent() { return signedContent.clone(); }
}
