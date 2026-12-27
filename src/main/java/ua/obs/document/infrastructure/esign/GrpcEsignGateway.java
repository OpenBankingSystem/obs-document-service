package ua.obs.document.infrastructure.esign;

import com.google.protobuf.ByteString;
import com.google.protobuf.Timestamp;
import io.grpc.ManagedChannel;
import io.grpc.StatusRuntimeException;
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts;
import io.grpc.netty.shaded.io.grpc.netty.NettyChannelBuilder;
import jakarta.annotation.PreDestroy;
import java.io.File;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import ua.obs.document.application.EvidenceVerifier;
import ua.obs.document.domain.*;
import ua.obs.esign.api.v1.AddSignatureRequest;
import ua.obs.esign.api.v1.EsignServiceGrpc;
import ua.obs.esign.api.v1.ReadAuthorizationRequest;
import ua.obs.esign.api.v1.RegisterDocumentRequest;
import ua.obs.esign.api.v1.SigningRequest;

@Component
public class GrpcEsignGateway implements EsignGateway {
    private final ManagedChannel channel;
    private final EsignProperties properties;
    private final ObjectMapper json;

    public GrpcEsignGateway(EsignProperties properties, ObjectMapper json) {
        this.properties = properties; this.json = json;
        if (!present(properties.target())) { channel = null; return; }
        if (!present(properties.certificate()) || !present(properties.privateKey()) || !present(properties.ca()))
            throw new IllegalArgumentException("Esign mTLS certificate, private key and CA are required");
        try {
            var tls = GrpcSslContexts.forClient().trustManager(new File(properties.ca()))
                    .keyManager(new File(properties.certificate()), new File(properties.privateKey())).build();
            channel = NettyChannelBuilder.forTarget(properties.target()).sslContext(tls).maxInboundMessageSize(8 * 1024 * 1024).build();
        } catch (Exception exception) { throw new IllegalStateException("Invalid esign TLS configuration", exception); }
    }

    @Override public SigningRegistration register(LoanDocument document) {
        var request = RegisterDocumentRequest.newBuilder().setClientId(document.clientId().toString())
                .setResourceType(EvidenceVerifier.RESOURCE_TYPE).setResourceId(document.id().toString())
                .setResourceRevision(document.applicationRevision()).setContentHash(document.contentHash())
                .setContent(ByteString.copyFrom(document.content()))
                .setDisplayJson(json.writeValueAsString(Map.of("applicationId", document.applicationId().toString(),
                        "applicationRevision", document.applicationRevision(), "loanType", document.loanType().name(),
                        "templateCode", document.templateCode(), "templateVersion", document.templateVersion(), "documentId", document.id().toString())))
                .addRequiredSigners(document.applicantUserId().toString()).setExpiresAt(timestamp(document.expiresAt()))
                .setIdempotencyKey("document:" + document.id()).build();
        try {
            SigningRequest result = stub().registerDocument(request);
            return new SigningRegistration(UUID.fromString(result.getId()), UUID.fromString(result.getClientId()),
                    result.getResourceType(), result.getResourceId(), result.getResourceRevision(), result.getContentHash(),
                    result.getSigningHash(), Base64.getDecoder().decode(result.getContentBase64()), result.getState(),
                    result.hasExpiresAt() ? instant(result.getExpiresAt()) : null, result.getTestSigning());
        } catch (StatusRuntimeException exception) { throw failure(exception); }
        catch (IllegalArgumentException exception) { throw new DocumentProblem(502, "INVALID_ESIGN_RESPONSE"); }
    }

    @Override public void addSignature(LoanDocument document, String token, String keyId, String signatureBase64, String idempotencyKey) {
        try {
            stub().addSignature(AddSignatureRequest.newBuilder().setCorporateContextToken(token)
                    .setRequestId(document.signingRequestId().toString()).setKeyId(keyId)
                    .setSignatureBase64(signatureBase64).setIdempotencyKey(idempotencyKey).build());
        } catch (StatusRuntimeException exception) { throw failure(exception); }
    }

    @Override public AuthorizationEvidence evidence(LoanDocument document) {
        try {
            var result = stub().readAuthorization(ReadAuthorizationRequest.newBuilder().setClientId(document.clientId().toString())
                    .setRequestId(document.signingRequestId().toString()).build());
            if (result.getTestApprovalsCount() != 0) throw new DocumentProblem(502, "INVALID_SIGNING_EVIDENCE");
            return new AuthorizationEvidence(UUID.fromString(result.getRequestId()), UUID.fromString(result.getClientId()),
                    result.getResourceType(), result.getResourceId(), result.getResourceRevision(), result.getContentHash(),
                    result.getSigningHash(), result.getState(), result.getSignaturesList().stream().map(signature ->
                        new AuthorizationEvidence.Signature(UUID.fromString(signature.getUserId()), UUID.fromString(signature.getKeyId()),
                                signature.getCertificateBase64(), signature.getSignatureBase64(),
                                signature.hasVerifiedAt() ? instant(signature.getVerifiedAt()) : null)).toList(),
                    Base64.getEncoder().encodeToString(result.getSignedContent().toByteArray()), result.getTestSigning());
        } catch (StatusRuntimeException exception) { throw failure(exception); }
        catch (IllegalArgumentException exception) { throw new DocumentProblem(502, "INVALID_ESIGN_RESPONSE"); }
    }

    private EsignServiceGrpc.EsignServiceBlockingStub stub() {
        if (channel == null) throw new DocumentProblem(503, "ESIGN_NOT_CONFIGURED");
        return EsignServiceGrpc.newBlockingStub(channel).withDeadlineAfter(properties.deadlineMs(), TimeUnit.MILLISECONDS);
    }
    private static DocumentProblem failure(StatusRuntimeException exception) {
        int status = switch (exception.getStatus().getCode()) {
            case INVALID_ARGUMENT -> 400;
            case UNAUTHENTICATED -> 401;
            case PERMISSION_DENIED -> 403;
            case NOT_FOUND -> 404;
            case ALREADY_EXISTS, ABORTED, FAILED_PRECONDITION -> 409;
            case RESOURCE_EXHAUSTED -> 429;
            case UNAVAILABLE, DEADLINE_EXCEEDED, CANCELLED -> 503;
            default -> 502;
        };
        String description = exception.getStatus().getDescription();
        String code = status < 500 && description != null && description.matches("[A-Z][A-Z0-9_]{0,100}")
                ? description : "ESIGN_UNAVAILABLE";
        return new DocumentProblem(status, code);
    }
    private static boolean present(String value) { return value != null && !value.isBlank(); }
    private static Timestamp timestamp(Instant value) { return Timestamp.newBuilder().setSeconds(value.getEpochSecond()).setNanos(value.getNano()).build(); }
    private static Instant instant(Timestamp value) { return Instant.ofEpochSecond(value.getSeconds(), value.getNanos()); }
    @PreDestroy public void close() { if (channel != null) channel.shutdown(); }
}
