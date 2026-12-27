package ua.obs.document.domain;

public interface EsignGateway {
    SigningRegistration register(LoanDocument document);
    void addSignature(LoanDocument document, String corporateContextToken, String keyId, String signatureBase64, String idempotencyKey);
    AuthorizationEvidence evidence(LoanDocument document);
}
