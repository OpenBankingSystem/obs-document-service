package ua.obs.document.infrastructure.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.TreeSet;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration(proxyBeanMethods = false)
public class DocumentSecurity {
    @Bean SecurityFilterChain documentHttpSecurity(HttpSecurity http, WorkloadProperties workloads) throws Exception {
        return http.csrf(csrf -> csrf.disable()).cors(cors -> cors.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable()).formLogin(form -> form.disable())
                .httpBasic(basic -> basic.disable()).logout(logout -> logout.disable())
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness").permitAll()
                        .requestMatchers("/internal/v1/documents", "/internal/v1/documents/**").authenticated().anyRequest().denyAll())
                .exceptionHandling(errors -> errors.authenticationEntryPoint((req, res, exception) -> error(res, 401, "WORKLOAD_AUTHENTICATION_REQUIRED"))
                        .accessDeniedHandler((req, res, exception) -> error(res, 403, "ACCESS_DENIED")))
                .addFilterBefore(new WorkloadFilter(workloads), AnonymousAuthenticationFilter.class).build();
    }

    static final class WorkloadFilter extends OncePerRequestFilter {
        private final WorkloadProperties workloads;
        WorkloadFilter(WorkloadProperties workloads) { this.workloads = workloads; }
        @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            String path = request.getServletPath();
            if (!path.equals("/internal/v1/documents") && !path.startsWith("/internal/v1/documents/")) { chain.doFilter(request, response); return; }
            response.setHeader("Cache-Control", "no-store");
            String identity = verifiedIdentity(request);
            if (identity == null) { error(response, 401, "WORKLOAD_AUTHENTICATION_REQUIRED"); return; }
            if (!workloads.callers().contains(identity)) { error(response, 403, "WORKLOAD_ACCESS_DENIED"); return; }
            if (request.getContentLengthLong() > 4L * 1024 * 1024) { error(response, 413, "REQUEST_TOO_LARGE"); return; }
            var context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(identity, null, List.of()));
            SecurityContextHolder.setContext(context);
            try { chain.doFilter(request, response); }
            finally { SecurityContextHolder.clearContext(); }
        }
    }

    static String verifiedIdentity(HttpServletRequest request) {
        if (!request.isSecure()) return null;
        Object attribute = request.getAttribute("jakarta.servlet.request.X509Certificate");
        if (!(attribute instanceof X509Certificate[] chain) || chain.length == 0) return null;
        try {
            var leaf = chain[0]; leaf.checkValidity();
            var alternatives = leaf.getSubjectAlternativeNames();
            if (alternatives == null) return null;
            var identities = new TreeSet<String>();
            for (var alternative : alternatives) {
                if (alternative.size() == 2 && Integer.valueOf(6).equals(alternative.getFirst()) && alternative.get(1) instanceof String identity) identities.add(identity);
            }
            return identities.size() == 1 && WorkloadProperties.valid(identities.first()) ? identities.first() : null;
        } catch (Exception exception) { return null; }
    }
    private static void error(HttpServletResponse response, int status, String code) throws IOException {
        response.setStatus(status); response.setContentType("application/json"); response.setHeader("Cache-Control", "no-store");
        response.getWriter().write("{\"code\":\"" + code + "\"}");
    }
}
