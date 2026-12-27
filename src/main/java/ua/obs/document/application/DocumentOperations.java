package ua.obs.document.application;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import ua.obs.document.domain.*;

/** Coordinates immutable document storage and independent, retryable signing operations. */
@Service
public class DocumentOperations {
    private final DocumentRepository documents;
    private final EsignGateway esign;
    private final LoanTemplateRegistry templates;
    private final EvidenceVerifier verifier;
    private final ObjectMapper json;
    private final Clock clock;
    public DocumentOperations(DocumentRepository documents, EsignGateway esign, LoanTemplateRegistry templates,
                              EvidenceVerifier verifier, ObjectMapper json, Clock clock) {
        this.documents = documents; this.esign = esign; this.templates = templates; this.verifier = verifier;
        this.json = json; this.clock = clock;
    }

    public DocumentView generate(GenerateDocument command, String idempotencyKey) {
        GenerateDocument.idempotency(idempotencyKey);
        byte[] content = templates.render(command);
        String fingerprint = DocumentHashes.sha256(json.writeValueAsBytes(List.of(command.clientId(), command.applicationId(),
                command.applicationRevision(), command.applicantUserId(), command.loanType(), command.templateCode(), command.templateVersion(), command.data())));
        var repeated = documents.findByIdempotencyKey(command.clientId(), idempotencyKey);
        if (repeated.isPresent()) return repeated(repeated.get(), fingerprint);
        if (documents.findByApplication(command.clientId(), command.applicationId(), command.applicationRevision()).isPresent())
            throw new DocumentProblem(409, "APPLICATION_REVISION_ALREADY_DOCUMENTED");
        var now = clock.instant();
        var document = new LoanDocument(UuidV7.create(now), command.clientId(), command.applicationId(), command.applicationRevision(),
                command.applicantUserId(), command.loanType(), command.templateCode(), command.templateVersion(), content,
                DocumentHashes.sha256(content), fingerprint, idempotencyKey, now, now.plus(Duration.ofHours(24)), null, null, null);
        try { return view(documents.insert(document)); }
        catch (DataIntegrityViolationException race) {
            return documents.findByIdempotencyKey(command.clientId(), idempotencyKey).map(existing -> repeated(existing, fingerprint))
                    .orElseThrow(() -> new DocumentProblem(409, "APPLICATION_REVISION_ALREADY_DOCUMENTED"));
        }
    }

    public DocumentView get(UUID clientId, UUID id) { return view(load(clientId, id)); }
    public LoanDocument content(UUID clientId, UUID id) { return load(clientId, id); }

    public DocumentView register(UUID clientId, UUID id) {
        LoanDocument document = load(clientId, id);
        requireCurrent(document);
        if (document.signingRequestId() != null) return view(document);
        SigningRegistration registration = esign.register(document);
        verifier.registration(document, registration);
        return view(documents.attachSigning(clientId, id, registration));
    }

    public DocumentView sign(UUID clientId, UUID id, String token, String keyId, String signatureBase64, String idempotencyKey) {
        GenerateDocument.idempotency(idempotencyKey);
        if (token == null || token.isBlank() || token.length() > 8192 || token.chars().anyMatch(Character::isWhitespace))
            throw new DocumentProblem(401, "INVALID_CORPORATE_CONTEXT_TOKEN");
        try { if (!GenerateDocument.uuidV7(UUID.fromString(keyId))) throw new IllegalArgumentException(); }
        catch (RuntimeException invalid) { throw new DocumentProblem(400, "INVALID_KEY_ID"); }
        if (signatureBase64 == null || signatureBase64.length() > 3 * 1024 * 1024 || signatureBase64.isBlank())
            throw new DocumentProblem(400, "INVALID_SIGNATURE");
        try { if (java.util.Base64.getDecoder().decode(signatureBase64).length == 0) throw new IllegalArgumentException(); }
        catch (IllegalArgumentException invalid) { throw new DocumentProblem(400, "INVALID_SIGNATURE"); }
        LoanDocument document = load(clientId, id);
        requireCurrent(document);
        if (document.signingRequestId() == null) throw new DocumentProblem(409, "SIGNING_REQUEST_REQUIRED");
        esign.addSignature(document, token, keyId, signatureBase64, idempotencyKey);
        return evidence(clientId, id);
    }

    public DocumentView evidence(UUID clientId, UUID id) {
        LoanDocument document = load(clientId, id);
        requireCurrent(document);
        if (document.signingRequestId() == null) throw new DocumentProblem(409, "SIGNING_REQUEST_REQUIRED");
        AuthorizationEvidence evidence = esign.evidence(document);
        verifier.authorization(document, evidence);
        return DocumentView.of(document, clock.instant(), evidence);
    }

    private DocumentView repeated(LoanDocument document, String fingerprint) {
        if (!document.fingerprint().equals(fingerprint)) throw new DocumentProblem(409, "IDEMPOTENCY_CONFLICT");
        return view(document);
    }
    private LoanDocument load(UUID clientId, UUID id) {
        if (!GenerateDocument.uuidV7(clientId) || !GenerateDocument.uuidV7(id)) throw new DocumentProblem(400, "INVALID_DOCUMENT_ID");
        return documents.find(clientId, id).orElseThrow(() -> new DocumentProblem(404, "DOCUMENT_NOT_FOUND"));
    }
    private void requireCurrent(LoanDocument document) {
        if (document.expired(clock.instant())) throw new DocumentProblem(410, "DOCUMENT_EXPIRED");
    }
    private DocumentView view(LoanDocument document) { return DocumentView.of(document, clock.instant(), null); }
}
