package com.bloodlink.auth.exception;

import com.bloodlink.auth.dto.ErreurResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** Transforme les exceptions en reponses HTTP propres (JSON + bon code). */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // 400 : regles des DTO non respectees (@NotBlank, @Email, @Size...)
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErreurResponse> validation(MethodArgumentNotValidException ex,
                                                     HttpServletRequest request) {
        Map<String, String> champs = new LinkedHashMap<>();
        for (FieldError erreur : ex.getBindingResult().getFieldErrors()) {
            champs.putIfAbsent(erreur.getField(), erreur.getDefaultMessage());
        }
        return construire(HttpStatus.BAD_REQUEST, "Donnees invalides", request, champs);
    }

    // 400 : JSON mal forme ou role inconnu
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErreurResponse> jsonIllisible(HttpMessageNotReadableException ex,
                                                       HttpServletRequest request) {
        return construire(HttpStatus.BAD_REQUEST,
                "Corps de requete invalide (JSON mal forme ou role inconnu : DONNEUR, CENTRE)",
                request, null);
    }

    // 401 : mauvais email ou mot de passe (critere SCRUM-60)
    @ExceptionHandler(IdentifiantsInvalidesException.class)
    public ResponseEntity<ErreurResponse> identifiants(IdentifiantsInvalidesException ex,
                                                       HttpServletRequest request) {
        return construire(HttpStatus.UNAUTHORIZED, ex.getMessage(), request, null);
    }

    // 401 : code OTP incorrect, expire ou trop d'essais
    @ExceptionHandler(OtpInvalideException.class)
    public ResponseEntity<ErreurResponse> otp(OtpInvalideException ex, HttpServletRequest request) {
        return construire(HttpStatus.UNAUTHORIZED, ex.getMessage(), request, null);
    }

    // 429 : nouveau code demande trop vite
    @ExceptionHandler(OtpRenvoiTropTotException.class)
    public ResponseEntity<ErreurResponse> renvoi(OtpRenvoiTropTotException ex, HttpServletRequest request) {
        return construire(HttpStatus.TOO_MANY_REQUESTS, ex.getMessage(), request, null);
    }

    // 403 : inscription en ADMIN interdite
    @ExceptionHandler(RoleNonAutoriseException.class)
    public ResponseEntity<ErreurResponse> role(RoleNonAutoriseException ex,
                                               HttpServletRequest request) {
        return construire(HttpStatus.FORBIDDEN, ex.getMessage(), request, null);
    }

    // 400 : code de verification faux, expire ou bloque [verification email]
    @ExceptionHandler(CodeVerificationInvalideException.class)
    public ResponseEntity<ErreurResponse> codeInvalide(CodeVerificationInvalideException ex,
                                                       HttpServletRequest request) {
        return construire(HttpStatus.BAD_REQUEST, ex.getMessage(), request, null);
    }

    // 400 : lien d'activation invalide, deja utilise ou expire [SCRUM-251]
    @ExceptionHandler(ActivationInvalideException.class)
    public ResponseEntity<ErreurResponse> activationInvalide(ActivationInvalideException ex, HttpServletRequest request) {
        return construire(HttpStatus.BAD_REQUEST, ex.getMessage(), request, null);
    }

    // 503 : center-service indisponible, rien n'a ete cree [SCRUM-251]
    @ExceptionHandler(ServiceCentreIndisponibleException.class)
    public ResponseEntity<ErreurResponse> serviceCentreIndisponible(ServiceCentreIndisponibleException ex, HttpServletRequest request) {
        return construire(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), request, null);
    }

    // 403 : route /api/admin/** appelee sans le role ADMIN [SCRUM-251]
    @ExceptionHandler(AccesAdminRefuseException.class)
    public ResponseEntity<ErreurResponse> accesAdminRefuse(AccesAdminRefuseException ex, HttpServletRequest request) {
        return construire(HttpStatus.FORBIDDEN, ex.getMessage(), request, null);
    }

    // 404 : aucun compte centre avec cet id [SCRUM-251]
    @ExceptionHandler(CompteCentreIntrouvableException.class)
    public ResponseEntity<ErreurResponse> compteCentreIntrouvable(CompteCentreIntrouvableException ex, HttpServletRequest request) {
        return construire(HttpStatus.NOT_FOUND, ex.getMessage(), request, null);
    }

    // 403 : compte desactive par l'administrateur [SCRUM-251]
    @ExceptionHandler(CompteDesactiveException.class)
    public ResponseEntity<ErreurResponse> compteDesactive(CompteDesactiveException ex,
                                                          HttpServletRequest request) {
        return construire(HttpStatus.FORBIDDEN, ex.getMessage(), request, null);
    }

    // 403 : mot de passe correct mais email pas encore confirme [verification email]
    @ExceptionHandler(EmailNonVerifieException.class)
    public ResponseEntity<ErreurResponse> emailNonVerifie(EmailNonVerifieException ex,
                                                          HttpServletRequest request) {
        return construire(HttpStatus.FORBIDDEN, ex.getMessage(), request, null);
    }

    // 409 : email deja utilise
    @ExceptionHandler(EmailDejaUtiliseException.class)
    public ResponseEntity<ErreurResponse> emailPris(EmailDejaUtiliseException ex,
                                                    HttpServletRequest request) {
        return construire(HttpStatus.CONFLICT, ex.getMessage(), request, null);
    }

    // 400 / 409 : double authentification par application (code faux, deja activee...)
    @ExceptionHandler(DeuxFacteursException.class)
    public ResponseEntity<ErreurResponse> deuxFacteurs(DeuxFacteursException ex, HttpServletRequest request) {
        return construire(ex.getStatut(), ex.getMessage(), request, null);
    }

    // 500 : erreur imprevue -> details dans les logs, jamais envoyes au client
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErreurResponse> inattendue(Exception ex, HttpServletRequest request) {
        // Erreurs Spring classiques (405 mauvaise methode, 404 URL inconnue...) : garder leur vrai code
        if (ex instanceof ErrorResponse erreurSpring) {
            HttpStatus status = HttpStatus.valueOf(erreurSpring.getStatusCode().value());
            return construire(status, status.getReasonPhrase(), request, null);
        }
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