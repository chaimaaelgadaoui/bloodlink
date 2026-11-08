package com.bloodlink.loyalty.exception;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Reponses d'erreur JSON uniformes : {"status": 409, "code": "STOCK_EPUISE", "message": "..."}. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, Object>> api(ApiException e) {
        return reponse(e.getStatus(), e.getCode(), e.getMessage(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> validation(MethodArgumentNotValidException e) {
        List<String> erreurs = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + " : " + f.getDefaultMessage())
                .sorted()
                .toList();
        return reponse(HttpStatus.BAD_REQUEST, "DONNEES_INVALIDES", "Donnees invalides", erreurs);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> corpsIllisible(HttpMessageNotReadableException e) {
        return reponse(HttpStatus.BAD_REQUEST, "CORPS_INVALIDE",
                "Corps de requete invalide (JSON mal forme ou type incorrect)", null);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> typeIncorrect(MethodArgumentTypeMismatchException e) {
        return reponse(HttpStatus.BAD_REQUEST, "PARAMETRE_INVALIDE", "Parametre invalide : " + e.getName(), null);
    }

    /** Contrainte d'unicite violee (course tres improbable sur un code ou un nom) : on demande de reessayer. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> conflit(DataIntegrityViolationException e) {
        return reponse(HttpStatus.CONFLICT, "CONFLIT", "Conflit : operation simultanee, reessayez", null);
    }

    private ResponseEntity<Map<String, Object>> reponse(HttpStatus status, String code, String message, List<String> erreurs) {
        Map<String, Object> corps = new LinkedHashMap<>();
        corps.put("status", status.value());
        corps.put("code", code);
        corps.put("message", message);
        if (erreurs != null) {
            corps.put("erreurs", erreurs);
        }
        return ResponseEntity.status(status).body(corps);
    }
}
