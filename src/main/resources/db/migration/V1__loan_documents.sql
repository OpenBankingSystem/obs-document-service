CREATE TABLE documents.loan_document (
    id uuid PRIMARY KEY,
    client_id uuid NOT NULL,
    application_id uuid NOT NULL,
    application_revision bigint NOT NULL CHECK (application_revision > 0),
    applicant_user_id uuid NOT NULL,
    loan_type varchar(32) NOT NULL CHECK (loan_type IN ('TERM_LOAN', 'CREDIT_LINE', 'OVERDRAFT')),
    template_code varchar(64) NOT NULL,
    template_version integer NOT NULL CHECK (template_version > 0),
    content bytea NOT NULL,
    content_hash varchar(64) NOT NULL,
    fingerprint varchar(64) NOT NULL,
    idempotency_key varchar(128) NOT NULL,
    created_at timestamp with time zone NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    signing_request_id uuid,
    signing_hash varchar(64),
    signing_content bytea,
    version bigint NOT NULL DEFAULT 0,
    CONSTRAINT uq_document_idempotency UNIQUE (client_id, idempotency_key),
    CONSTRAINT uq_document_application_revision UNIQUE (client_id, application_id, application_revision),
    CONSTRAINT ck_signing_complete CHECK ((signing_request_id IS NULL AND signing_hash IS NULL AND signing_content IS NULL)
        OR (signing_request_id IS NOT NULL AND signing_hash IS NOT NULL AND signing_content IS NOT NULL)),
    CONSTRAINT ck_document_expiration CHECK (expires_at > created_at)
);
CREATE INDEX ix_document_application ON documents.loan_document (client_id, application_id);
