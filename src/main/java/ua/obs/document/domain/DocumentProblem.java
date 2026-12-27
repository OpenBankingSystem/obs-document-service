package ua.obs.document.domain;

public final class DocumentProblem extends RuntimeException {
    private final int status;
    private final String code;
    public DocumentProblem(int status, String code) { super(code); this.status = status; this.code = code; }
    public int status() { return status; }
    public String code() { return code; }
}
