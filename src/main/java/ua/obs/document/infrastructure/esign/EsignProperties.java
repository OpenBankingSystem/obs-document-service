package ua.obs.document.infrastructure.esign;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("documents.esign")
public record EsignProperties(String target, String certificate, String privateKey, String ca, long deadlineMs) {
    public EsignProperties {
        boolean any=present(target)||present(certificate)||present(privateKey)||present(ca);
        if (any && (!present(target)||!present(certificate)||!present(privateKey)||!present(ca))) throw new IllegalArgumentException("Esign target and mTLS material must be configured together");
        if (deadlineMs < 1 || deadlineMs > 30_000) throw new IllegalArgumentException("Esign deadline must be 1..30000 milliseconds");
    }
    private static boolean present(String value) { return value!=null && !value.isBlank(); }
}
