package ua.obs.document;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;
import ua.obs.document.application.*;
import ua.obs.document.domain.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@ActiveProfiles("test")
class DocumentRuntimeIntegrationTest {
    @Autowired DocumentOperations operations;
    @Autowired ObjectMapper json;
    @Autowired DocumentRepository repository;
    @MockitoBean EsignGateway esign;
    UUID clientId, applicationId, applicantId;
    @BeforeEach void setup() { clientId=UuidV7.create(Instant.now()); applicationId=UuidV7.create(Instant.now()); applicantId=UuidV7.create(Instant.now()); }
    @Test void generatesEachLoanTypeWithImmutableEscapedBytesAndIdempotency() {
        for (LoanType type:LoanType.values()) {
            var command=command(type);
            var first=operations.generate(command,"generate-"+type);
            var repeated=operations.generate(command,"generate-"+type);
            assertThat(repeated.id()).isEqualTo(first.id());
            var content=operations.content(clientId,first.id()).content();
            assertThat(DocumentHashes.sha256(content)).isEqualTo(first.contentHash());
            assertThat(new String(content,java.nio.charset.StandardCharsets.UTF_8)).contains("&lt;script&gt;","&amp;","termMonths").doesNotContain("<script>");
            var changed=new TreeMap<>(command.data()); changed.put("amount","20000");
            var altered=new GenerateDocument(clientId,command.applicationId(),1,type,command.templateCode(),1,applicantId,changed);
            assertThatThrownBy(() -> operations.generate(altered,"generate-"+type)).isInstanceOf(DocumentProblem.class).hasMessage("IDEMPOTENCY_CONFLICT");
        }
    }
    @Test void registerThenReadProductionEvidenceBindsExactEnvelopeAndClient() {
        var generated=operations.generate(command(LoanType.TERM_LOAN),"generate");
        when(esign.register(any())).thenAnswer(invocation -> registration(invocation.getArgument(0),false));
        var registered=operations.register(clientId,generated.id());
        assertThat(registered.signingContentBase64()).isNotBlank();
        when(esign.evidence(any())).thenAnswer(invocation -> evidence(invocation.getArgument(0),false));
        var signed=operations.evidence(clientId,generated.id());
        assertThat(signed.state()).isEqualTo("SIGNED");
        assertThat(signed.authorizationEvidence().signatures()).hasSize(1);
        UUID stranger=UuidV7.create(Instant.now());
        assertThatThrownBy(() -> operations.get(stranger,generated.id())).isInstanceOf(DocumentProblem.class).hasMessage("DOCUMENT_NOT_FOUND");
        doAnswer(invocation -> evidence(invocation.getArgument(0),true)).when(esign).evidence(any());
        assertThatThrownBy(() -> operations.evidence(clientId,generated.id())).isInstanceOf(DocumentProblem.class).hasMessage("INVALID_SIGNING_EVIDENCE");
    }
    @Test void tamperedRegistrationAndUnsupportedTemplateAreRejected() {
        var generated=operations.generate(command(LoanType.TERM_LOAN),"generate");
        when(esign.register(any())).thenAnswer(invocation -> {
            var valid=registration(invocation.getArgument(0),false);
            return new SigningRegistration(valid.id(),valid.clientId(),valid.resourceType(),valid.resourceId(),valid.resourceRevision(),"0".repeat(64),valid.signingHash(),valid.signedContent(),valid.state(),valid.expiresAt(),false);
        });
        assertThatThrownBy(() -> operations.register(clientId,generated.id())).isInstanceOf(DocumentProblem.class).hasMessage("INVALID_SIGNING_EVIDENCE");
        var command=command(LoanType.TERM_LOAN);
        var invalid=new GenerateDocument(clientId,applicationId,1,LoanType.TERM_LOAN,"OVERDRAFT_APPLICATION",1,applicantId,command.data());
        assertThatThrownBy(() -> operations.generate(invalid,"wrong-template")).isInstanceOf(DocumentProblem.class).hasMessage("UNSUPPORTED_LOAN_TEMPLATE");
    }
    @Test void longSchedulesFitDocumentAndReturnedBytesAreDefensiveCopies() {
        var command=command(LoanType.TERM_LOAN); var fields=new TreeMap<>(command.data());fields.put("paymentSchedule","x".repeat(100000));
        var generated=operations.generate(new GenerateDocument(clientId,applicationId,1,LoanType.TERM_LOAN,command.templateCode(),1,applicantId,fields),"long-schedule");
        var document=operations.content(clientId,generated.id());byte[] original=document.content();original[0]=0;
        assertThat(document.content()[0]).isNotZero();assertThat(document.content().length).isGreaterThan(100000);
    }
    private GenerateDocument command(LoanType type) {
        return new GenerateDocument(clientId,UuidV7.create(Instant.now()),1,type,type.name()+"_APPLICATION",1,applicantId,
                Map.of("productCode","BUSINESS","productName","<script> & business","amount","10000","currency","UAH","termMonths","12","annualInterestRate","18"));
    }
    private SigningRegistration registration(LoanDocument d,boolean test) {
        var values=new LinkedHashMap<String,Object>();values.put("schema","obs-esign-envelope-v1");values.put("clientId",d.clientId().toString());
        values.put("resourceType",EvidenceVerifier.RESOURCE_TYPE);values.put("resourceId",d.id().toString());values.put("resourceRevision",d.applicationRevision());
        values.put("contentHash",d.contentHash());values.put("payloadBase64",Base64.getEncoder().encodeToString(d.content()));
        byte[] bytes=json.writeValueAsBytes(values);
        return new SigningRegistration(UuidV7.create(Instant.now()),d.clientId(),EvidenceVerifier.RESOURCE_TYPE,d.id().toString(),d.applicationRevision(),d.contentHash(),DocumentHashes.sha256(bytes),bytes,"OPEN",d.expiresAt(),test);
    }
    private AuthorizationEvidence evidence(LoanDocument d,boolean test) {
        return new AuthorizationEvidence(d.signingRequestId(),d.clientId(),EvidenceVerifier.RESOURCE_TYPE,d.id().toString(),d.applicationRevision(),d.contentHash(),d.signingHash(),"VERIFIED",
                List.of(new AuthorizationEvidence.Signature(d.applicantUserId(),UuidV7.create(Instant.now()),"Y2VydGlmaWNhdGU=","c2lnbmF0dXJl",d.createdAt().plusMillis(1))),Base64.getEncoder().encodeToString(d.signingContent()),test);
    }
}
