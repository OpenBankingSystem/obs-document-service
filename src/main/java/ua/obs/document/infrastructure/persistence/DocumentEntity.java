package ua.obs.document.infrastructure.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ua.obs.document.domain.LoanDocument;
import ua.obs.document.domain.LoanType;

@Entity
@Table(name = "loan_document", schema = "documents")
class DocumentEntity {
    @Id UUID id;
    @Column(nullable = false, updatable = false) UUID clientId;
    @Column(nullable = false, updatable = false) UUID applicationId;
    @Column(nullable = false, updatable = false) long applicationRevision;
    @Column(nullable = false, updatable = false) UUID applicantUserId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32, updatable = false) LoanType loanType;
    @Column(nullable = false, length = 64, updatable = false) String templateCode;
    @Column(nullable = false, updatable = false) int templateVersion;
    @JdbcTypeCode(SqlTypes.VARBINARY) @Column(nullable = false, columnDefinition = "bytea", updatable = false) byte[] content;
    @Column(nullable = false, length = 64, updatable = false) String contentHash;
    @Column(nullable = false, length = 64, updatable = false) String fingerprint;
    @Column(nullable = false, length = 128, updatable = false) String idempotencyKey;
    @Column(nullable = false, updatable = false) Instant createdAt;
    @Column(nullable = false, updatable = false) Instant expiresAt;
    UUID signingRequestId;
    @Column(length = 64) String signingHash;
    @JdbcTypeCode(SqlTypes.VARBINARY) @Column(columnDefinition = "bytea") byte[] signingContent;
    @Version long version;

    protected DocumentEntity() {}
    static DocumentEntity from(LoanDocument document) {
        var entity = new DocumentEntity();
        entity.id = document.id(); entity.clientId = document.clientId(); entity.applicationId = document.applicationId();
        entity.applicationRevision = document.applicationRevision(); entity.applicantUserId = document.applicantUserId();
        entity.loanType = document.loanType(); entity.templateCode = document.templateCode(); entity.templateVersion = document.templateVersion();
        entity.content = document.content(); entity.contentHash = document.contentHash(); entity.fingerprint = document.fingerprint();
        entity.idempotencyKey = document.idempotencyKey(); entity.createdAt = document.createdAt(); entity.expiresAt = document.expiresAt();
        entity.signingRequestId = document.signingRequestId(); entity.signingHash = document.signingHash(); entity.signingContent = document.signingContent();
        return entity;
    }
    LoanDocument domain() {
        return new LoanDocument(id, clientId, applicationId, applicationRevision, applicantUserId, loanType, templateCode, templateVersion,
                content, contentHash, fingerprint, idempotencyKey, createdAt, expiresAt, signingRequestId, signingHash, signingContent);
    }
}
