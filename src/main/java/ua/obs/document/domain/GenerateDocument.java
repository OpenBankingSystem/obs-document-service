package ua.obs.document.domain;

import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

public record GenerateDocument(UUID clientId, UUID applicationId, long applicationRevision, LoanType loanType,
                               String templateCode, int templateVersion, UUID applicantUserId, Map<String, String> data) {
    public GenerateDocument {
        if (!uuidV7(clientId) || !uuidV7(applicationId) || !uuidV7(applicantUserId)
                || applicationRevision < 1 || loanType == null || templateCode == null || templateVersion < 1
                || data == null || data.isEmpty() || data.size() > 64) throw invalid();
        var canonical = new TreeMap<String, String>();
        data.forEach((key, value) -> {
            if (key == null || !key.matches("[A-Za-z][A-Za-z0-9]{0,63}") || value == null
                    || value.isBlank() || value.length() > ("paymentSchedule".equals(key) ? 262144 : 4096) || value.chars().anyMatch(c -> c < 32 && c != '\n' && c != '\t')) throw invalid();
            canonical.put(key, value);
        });
        for (String field : new String[]{"productCode", "productName", "amount", "currency", "termMonths", "annualInterestRate"}) {
            if (!canonical.containsKey(field)) throw new DocumentProblem(400, "MISSING_DOCUMENT_TERM_" + field);
        }
        data = java.util.Collections.unmodifiableSortedMap(canonical);
    }
    public static boolean uuidV7(UUID value) { return value != null && value.version() == 7 && value.variant() == 2; }
    public static void idempotency(String key) {
        if (key == null || !key.matches("[A-Za-z0-9_.:-]{1,128}")) throw new DocumentProblem(400, "INVALID_IDEMPOTENCY_KEY");
    }
    private static DocumentProblem invalid() { return new DocumentProblem(400, "INVALID_DOCUMENT_REQUEST"); }
}
