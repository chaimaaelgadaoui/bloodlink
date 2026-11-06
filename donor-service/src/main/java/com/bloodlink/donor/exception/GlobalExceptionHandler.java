package com.bloodlink.donor.exception;

import com.bloodlink.donor.dto.ErreurResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** Transforme les exceptions en reponses HTTP claires (JSON + bon code) [SCRUM-62]. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // 400 : regles du DTO non respectees (email, groupe sanguin, poids...)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErreurResponse> validation(MethodArgumentNotValidException ex,
                                                     HttpServletRequest request) {
        Map<String, String> champs = new LinkedHashMap<>();
        for (FieldError erreur : ex.getBindingResult().getFieldErrors()) {
            String champ = "ageValide".equals(erreur.getField()) ? "dateNaissance" : erreur.getField();
            champs.putIfAbsent(champ, erreur.getDefaultMessage());
        }
        return construire(HttpStatus.BAD_REQUEST, "Donnees invalides", request, champs);
    }

    // 400 : JSON mal forme (date illisible, texte a la place d'un nombre...)
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErreurResponse> jsonIllisible(HttpMessageNotReadableException ex,
                                                       HttpServletRequest request) {
        return construire(HttpStatus.BAD_REQUEST,
                "Corps de requete invalide (dates au format AAAA-MM-JJ, nombres sans guillemets)",
                request, null);
    }

    // 401 : pas d'identite (requete qui n'est pas passee par la gateway)
    @ExceptionHandler(NonAuthentifieException.class)
    public ResponseEntity<ErreurResponse> nonAuthentifie(NonAuthentifieException ex,
                                                         HttpServletRequest request) {
        return construire(HttpStatus.UNAUTHORIZED, ex.getMessage(), request, null);
    }

    // 403 : role autre que DONNEUR
    @ExceptionHandler(AccesRefuseException.class)
    public ResponseEntity<ErreurResponse> accesRefuse(AccesRefuseException ex,
                                                      HttpServletRequest request) {
        return construire(HttpStatus.FORBIDDEN, ex.getMessage(), request, null);
    }

    // 404 : pas encore de profil
    @ExceptionHandler(ProfilIntrouvableException.class)
    public ResponseEntity<ErreurResponse> introuvable(ProfilIntrouvableException ex,
                                                      HttpServletRequest request) {
        return construire(HttpStatus.NOT_FOUND, ex.getMessage(), request, null);
    }

    // 409 : email deja pris par un autre donneur
    @ExceptionHandler(EmailDejaUtiliseException.class)
    public ResponseEntity<ErreurResponse> emailPris(EmailDejaUtiliseException ex,
                                                    HttpServletRequest request) {
        return construire(HttpStatus.CONFLICT, ex.getMessage(), request, null);
    }

    // 500 : erreur imprevue -> details dans les logs, jamais envoyes au client
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErreurResponse> inattendue(Exception ex, HttpServletRequest request) {
        log.error("Erreur inattendue sur {}", request.getRequestURI(), ex);
        return construire(HttpStatus.INTERNAL_SERVER_ERROR,
                "Erreur interne, reessayez plus tard", request, null);
    }

    private ResponseEntity<ErreurResponse> construire(HttpStatus status, String message,
                                                      HttpServletRequest request,
                                                      Map<String, String> details) {
        ErreurResponse corps = new ErreurResponse(
                Instant.now(),
                status.value(),
                status.getReasonPhrase(),
                message,
                request.getRequestURI(),
                details);
        return ResponseEntity.status(status).body(corps);
    }
}