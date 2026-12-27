package ua.obs.document.application;

import java.security.MessageDigest;
import java.time.Clock;
import java.util.Base64;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import ua.obs.document.domain.AuthorizationEvidence;
import ua.obs.document.domain.DocumentHashes;
import ua.obs.document.domain.DocumentProblem;
import ua.obs.document.domain.GenerateDocument;
import ua.obs.document.domain.LoanDocument;
import ua.obs.document.domain.SigningRegistration;

/** Trust the mTLS esign verifier only after binding evidence to this exact resource and payload. */
@Component
public class EvidenceVerifier {
    public static final String RESOURCE_TYPE = "LOAN_APPLICATION_DOCUMENT";
    private final ObjectMapper json;
    private final Clock clock;
    public EvidenceVerifier(ObjectMapper json, Clock clock) { this.json = json; this.clock = clock; }

    public void registration(LoanDocument document, SigningRegistration registration) {
        if (!GenerateDocument.uuidV7(registration.id()) || registration.testSigning()
                || !document.clientId().equals(registration.clientId()) || !RESOURCE_TYPE.equals(registration.resourceType())
                || !document.id().toString().equals(registration.resourceId()) || document.applicationRevision() != registration.resourceRevision()
                || !document.contentHash().equals(registration.contentHash()) || registration.expiresAt() == null
                || !document.expiresAt().equals(registration.expiresAt())
                || !List.of("OPEN", "VERIFIED").contains(registration.state())) throw invalid();
        envelope(document, registration.signedContent(), registration.signingHash());
    }

    public void authorization(LoanDocument document, AuthorizationEvidence evidence) {
        if (document.expired(clock.instant())) throw new DocumentProblem(410, "DOCUMENT_EXPIRED");
        if (document.signingRequestId() == null || !document.signingRequestId().equals(evidence.requestId())
                || evidence.testSigning() || !document.clientId().equals(evidence.clientId())
                || !RESOURCE_TYPE.equals(evidence.resourceType()) || !document.id().toString().equals(evidence.resourceId())
                || document.applicationRevision() != evidence.resourceRevision() || !document.contentHash().equals(evidence.contentHash())
                || !document.signingHash().equals(evidence.signingHash()) || !"VERIFIED".equals(evidence.state())
                || evidence.signatures().size() != 1) throw invalid();
        var signature = evidence.signatures().getFirst();
        if (!document.applicantUserId().equals(signature.userId()) || !GenerateDocument.uuidV7(signature.keyId())
                || signature.verifiedAt() == null || signature.verifiedAt().isAfter(clock.instant())
                || signature.verifiedAt().isBefore(document.createdAt()) || !signature.verifiedAt().isBefore(document.expiresAt())) throw invalid();
        decode(signature.certificateBase64());
        decode(signature.signatureBase64());
        byte[] content = decode(evidence.signedContentBase64());
        if (!MessageDigest.isEqual(content, document.signingContent())) throw invalid();
        envelope(document, content, evidence.signingHash());
    }

    private void envelope(LoanDocument document, byte[] content, String signingHash) {
        if (content == null || content.length == 0 || content.length > 4 * 1024 * 1024
                || !DocumentHashes.sha256(content).equals(signingHash)) throw invalid();
        try {
            JsonNode envelope = json.readTree(content);
            if (!envelope.isObject() || envelope.size() != 7 || !"obs-esign-envelope-v1".equals(envelope.path("schema").asString())
                    || !document.clientId().toString().equals(envelope.path("clientId").asString())
                    || !RESOURCE_TYPE.equals(envelope.path("resourceType").asString())
                    || !document.id().toString().equals(envelope.path("resourceId").asString())
                    || !envelope.path("resourceRevision").isIntegralNumber()
                    || document.applicationRevision() != envelope.path("resourceRevision").asLong()
                    || !document.contentHash().equals(envelope.path("contentHash").asString())
                    || !MessageDigest.isEqual(document.content(), decode(envelope.path("payloadBase64").asString()))) throw invalid();
        } catch (DocumentProblem problem) { throw problem; }
        catch (RuntimeException exception) { throw invalid(); }
    }
    private static byte[] decode(String encoded) {
        try {
            if (encoded == null || encoded.isBlank() || encoded.length() > 6 * 1024 * 1024) throw invalid();
            byte[] result = Base64.getDecoder().decode(encoded);
            if (result.length == 0) throw invalid();
            return result;
        } catch (IllegalArgumentException exception) { throw invalid(); }
    }
    private static DocumentProblem invalid() { return new DocumentProblem(502, "INVALID_SIGNING_EVIDENCE"); }
}
