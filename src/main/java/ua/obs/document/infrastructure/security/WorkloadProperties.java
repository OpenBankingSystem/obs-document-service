package ua.obs.document.infrastructure.security;

import java.net.URI;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("documents.workloads")
public record WorkloadProperties(Set<String> callers) {
    public WorkloadProperties {
        callers = callers == null ? Set.of() : Set.copyOf(callers);
        if (callers.stream().anyMatch(identity -> !valid(identity))) throw new IllegalArgumentException("Workload callers must be SPIFFE URI SANs");
    }
    static boolean valid(String identity) {
        try {
            var uri = URI.create(identity);
            return "spiffe".equals(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null && uri.getPort() == -1
                    && uri.getQuery() == null && uri.getFragment() == null && uri.getPath() != null && uri.getPath().length() > 1;
        } catch (RuntimeException exception) { return false; }
    }
}
