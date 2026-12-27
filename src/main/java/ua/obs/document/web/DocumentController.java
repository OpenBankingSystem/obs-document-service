package ua.obs.document.web;

import java.util.Collections;
import java.util.UUID;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ua.obs.document.application.DocumentOperations;
import ua.obs.document.application.DocumentView;
import ua.obs.document.domain.DocumentProblem;
import ua.obs.document.domain.GenerateDocument;

@RestController
@RequestMapping("/internal/v1/documents")
public class DocumentController {
    private final DocumentOperations operations;
    public DocumentController(DocumentOperations operations) { this.operations=operations; }
    @PostMapping public DocumentView generate(@RequestHeader("Idempotency-Key") String key,@RequestBody GenerateDocument command) { return operations.generate(command,key); }
    @GetMapping("/{id}") public DocumentView get(@PathVariable UUID id,@RequestParam UUID clientId) { return operations.get(clientId,id); }
    @GetMapping(value="/{id}/content",produces="text/html;charset=UTF-8")
    public ResponseEntity<byte[]> content(@PathVariable UUID id,@RequestParam UUID clientId) {
        var document=operations.content(clientId,id);
        return ResponseEntity.ok().header("Content-Disposition","attachment; filename=loan-application-"+id+".html")
                .header("X-Content-Hash",document.contentHash()).header("Content-Security-Policy","default-src 'none'; sandbox").body(document.content());
    }
    @PostMapping("/{id}/signing-requests") public DocumentView register(@PathVariable UUID id,@RequestParam UUID clientId) { return operations.register(clientId,id); }
    public record Signature(String keyId,String signatureBase64) { @Override public String toString() { return "Signature[keyId="+keyId+"]"; } }
    @PostMapping("/{id}/signatures") public DocumentView sign(@PathVariable UUID id,@RequestParam UUID clientId,@RequestHeader("Idempotency-Key") String key,
            @RequestBody Signature signature,HttpServletRequest request) {
        var headers=Collections.list(request.getHeaders("Authorization"));
        if (headers.size()!=1 || !headers.getFirst().startsWith("Bearer ")) throw new DocumentProblem(401,"CORPORATE_CONTEXT_REQUIRED");
        return operations.sign(clientId,id,headers.getFirst().substring(7),signature.keyId(),signature.signatureBase64(),key);
    }
    @GetMapping("/{id}/evidence") public DocumentView evidence(@PathVariable UUID id,@RequestParam UUID clientId) { return operations.evidence(clientId,id); }
}
