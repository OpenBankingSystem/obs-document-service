package ua.obs.document.infrastructure.security;

import java.security.cert.X509Certificate;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocumentSecurityTest {
    @Test void workloadHeadersAndBearerCannotImpersonateTlsIdentity() throws Exception {
        var request=request();request.addHeader("X-Workload-Identity","spiffe://obs/loan");request.addHeader("Authorization","Bearer any-token");
        var response=new MockHttpServletResponse();
        new DocumentSecurity.WorkloadFilter(new WorkloadProperties(Set.of("spiffe://obs/loan"))).doFilter(request,response,(req,res) -> { throw new AssertionError(); });
        assertThat(response.getStatus()).isEqualTo(401);
    }
    @Test void actualAllowlistedCertificatePassesAndContextIsCleared() throws Exception {
        var certificate=mock(X509Certificate.class);
        when(certificate.getSubjectAlternativeNames()).thenReturn(List.of(List.of(6,"spiffe://obs/loan")));
        var request=request();request.setSecure(true);request.setAttribute("jakarta.servlet.request.X509Certificate",new X509Certificate[]{certificate});
        var called=new AtomicBoolean();
        new DocumentSecurity.WorkloadFilter(new WorkloadProperties(Set.of("spiffe://obs/loan"))).doFilter(request,new MockHttpServletResponse(),(req,res) -> called.set(true));
        assertThat(called).isTrue();assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();verify(certificate).checkValidity();
    }
    @Test void ambiguousCertificateIdentitiesAreRejected() throws Exception {
        var certificate=mock(X509Certificate.class);
        when(certificate.getSubjectAlternativeNames()).thenReturn(List.of(List.of(6,"spiffe://obs/loan"),List.of(6,"spiffe://obs/other")));
        var request=request();request.setSecure(true);request.setAttribute("jakarta.servlet.request.X509Certificate",new X509Certificate[]{certificate});
        assertThat(DocumentSecurity.verifiedIdentity(request)).isNull();
    }
    private static MockHttpServletRequest request() { var request=new MockHttpServletRequest();request.setServletPath("/internal/v1/documents");return request; }
}
