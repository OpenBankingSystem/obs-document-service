package ua.obs.document.web;

import java.util.Map;
import org.springframework.dao.*;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import ua.obs.document.domain.DocumentProblem;

@RestControllerAdvice
public class DocumentExceptionHandler {
    @ExceptionHandler(DocumentProblem.class) ResponseEntity<?> problem(DocumentProblem p) { return error(p.status(),p.code()); }
    @ExceptionHandler({IllegalArgumentException.class,HttpMessageNotReadableException.class,MethodArgumentTypeMismatchException.class})
    ResponseEntity<?> invalid(Exception ignored) { return error(400,"INVALID_REQUEST"); }
    @ExceptionHandler({DataIntegrityViolationException.class,OptimisticLockingFailureException.class,PessimisticLockingFailureException.class})
    ResponseEntity<?> conflict(Exception ignored) { return error(409,"PERSISTENCE_CONFLICT"); }
    @ExceptionHandler(DataAccessException.class) ResponseEntity<?> persistence(Exception ignored) { return error(503,"PERSISTENCE_UNAVAILABLE"); }
    private static ResponseEntity<?> error(int status,String code) { return ResponseEntity.status(status).header("Cache-Control","no-store").body(Map.of("code",code)); }
}
