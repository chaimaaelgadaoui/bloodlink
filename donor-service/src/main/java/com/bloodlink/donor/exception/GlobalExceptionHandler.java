package com.bloodlink.donor.exception;

import com.bloodlink.donor.dto.ErreurResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/** Transforme les exceptions en reponses HTTP claires (JSON + bon code) [SCRUM-62, SCRUM-74]. */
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

    // 400 : parametre d'URL du mauvais type (identifiant non numerique, date illisible) [SCRUM-263]
    // Sans ce cas, l'erreur tombait dans le 500 generique (constat du scan DAST OWASP ZAP).
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ErreurResponse> parametreInvalide(MethodArgumentTypeMismatchException ex,
                                                            HttpServletRequest request) {
        return construire(HttpStatus.BAD_REQUEST,
                "Parametre invalide : " + ex.getName(), request, null);
    }

    // 400 : fichier vide, type non autorise ou contenu falsifie [SCRUM-74]
    @ExceptionHandler(FichierInvalideException.class)
    public ResponseEntity<ErreurResponse> fichierInvalide(FichierInvalideException ex,
                                                         HttpServletRequest request) {
        return construire(HttpStatus.BAD_REQUEST, ex.getMessage(), request, null);
    }

    // 400 : champ "fichier" absent de la requete [SCRUM-74]
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ErreurResponse> fichierManquant(MissingServletRequestPartException ex,
                                                         HttpServletRequest request) {
        return construire(HttpStatus.BAD_REQUEST,
                "Le fichier est obligatoire (champ 'fichier')", request, null);
    }

    // 413 : fichier de plus de 5 Mo [SCRUM-74]
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErreurResponse> tropVolumineux(MaxUploadSizeExceededException ex,
                                                        HttpServletRequest request) {
        return construire(HttpStatus.CONTENT_TOO_LARGE,
                "Fichier trop volumineux : 5 Mo maximum", request, null);
    }

    // 400 : requete qui n'est pas en multipart/form-data [SCRUM-74]
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ErreurResponse> multipartInvalide(MultipartException ex,
                                                           HttpServletRequest request) {
        return construire(HttpStatus.BAD_REQUEST,
                "La requete doit etre envoyee en multipart/form-data", request, null);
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

    // 404 : document inexistant OU d'un autre donneur (on ne revele pas qu'il existe) [SCRUM-74]
    @ExceptionHandler(DocumentIntrouvableException.class)
    public ResponseEntity<ErreurResponse> documentIntrouvable(DocumentIntrouvableException ex,
                                                              HttpServletRequest request) {
        return construire(HttpStatus.NOT_FOUND, ex.getMessage(), request, null);
    }

    // 409 : email deja pris par un autre donneur
    @ExceptionHandler(EmailDejaUtiliseException.class)
    public ResponseEntity<ErreurResponse> emailPris(EmailDejaUtiliseException ex,
                                                    HttpServletRequest request) {
        return construire(HttpStatus.CONFLICT, ex.getMessage(), request, null);
    }

    // Erreurs Spring classiques (405 mauvaise methode, 404 URL inconnue...) : garder leur vrai code
    // Erreurs levees avec un statut precis (ex. 400 groupe inconnu, 403 appel externe) : on garde le message [SCRUM-244]
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<ErreurResponse> statutExplicite(ResponseStatusException ex, HttpServletRequest request) {
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        String message = ex.getReason() != null ? ex.getReason() : status.getReasonPhrase();
        return construire(status, message, request, null);
    }

    // 500 : erreur imprevue -> details dans les logs, jamais envoyes au client
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErreurResponse> inattendue(Exception ex, HttpServletRequest request) {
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