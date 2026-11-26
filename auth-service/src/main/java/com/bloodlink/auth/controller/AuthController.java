package com.bloodlink.auth.controller;

import com.bloodlink.auth.dto.AuthResponse;
import com.bloodlink.auth.dto.LoginRequest;
import com.bloodlink.auth.dto.OtpDefiResponse;
import com.bloodlink.auth.dto.RenvoyerOtpRequest;
import com.bloodlink.auth.dto.VerifierOtpRequest;
import com.bloodlink.auth.dto.RegisterRequest;
import com.bloodlink.auth.dto.RenvoiVerificationRequest;
import com.bloodlink.auth.dto.UtilisateurResponse;
import com.bloodlink.auth.dto.VerificationCodeRequest;
import com.bloodlink.auth.exception.CodeVerificationInvalideException;
import com.bloodlink.auth.service.AuthService;
import com.bloodlink.auth.service.VerificationEmailService;
import com.bloodlink.auth.service.VerificationEmailService.ResultatVerification;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final VerificationEmailService verificationEmailService;

    public AuthController(AuthService authService, VerificationEmailService verificationEmailService) {
        this.authService = authService;
        this.verificationEmailService = verificationEmailService;
    }

    /** Inscription : 201 si OK (un code de verification est envoye par email), 400, 409 si email deja pris, 403 si role ADMIN. */
    @PostMapping("/register")
    public ResponseEntity<UtilisateurResponse> register(@Valid @RequestBody RegisterRequest request) {
        UtilisateurResponse reponse = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(reponse);
    }

    /** Connexion, etape 1 : 200 + defi OTP si le mot de passe est bon, 401 si identifiants incorrects, 403 si email non verifie. */
    @PostMapping("/login")
    public ResponseEntity<OtpDefiResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /** Connexion, etape 2 : 200 + JWT si le code est bon, 401 si incorrect ou expire. */
    @PostMapping("/verify-otp")
    public ResponseEntity<AuthResponse> verifierOtp(@Valid @RequestBody VerifierOtpRequest request) {
        return ResponseEntity.ok(authService.verifierOtp(request.defiId(), request.code()));
    }

    /** Nouveau code : 200, 401 si le defi a expire, 429 si demande trop tot. */
    @PostMapping("/resend-otp")
    public ResponseEntity<OtpDefiResponse> renvoyerOtp(@Valid @RequestBody RenvoyerOtpRequest request) {
        return ResponseEntity.ok(authService.renvoyerOtp(request.defiId()));
    }

    /** Code a 6 chiffres recu par email : 200 si correct, 400 sinon [verification email]. */
    @PostMapping("/verify-email")
    public ResponseEntity<Map<String, String>> verifierEmail(@Valid @RequestBody VerificationCodeRequest request) {
        ResultatVerification resultat = verificationEmailService.verifier(request.email(), request.code());
        switch (resultat) {
            case OK -> { return ResponseEntity.ok(Map.of("message", "Email verifie : vous pouvez maintenant vous connecter")); }
            case EXPIRE -> throw new CodeVerificationInvalideException("Code expire : demandez un nouveau code");
            case TROP_D_ESSAIS -> throw new CodeVerificationInvalideException("Trop d'essais : demandez un nouveau code");
            default -> throw new CodeVerificationInvalideException("Code incorrect");
        }
    }

    /** Renvoi du code : toujours 202 et le meme message (ne revele pas si le compte existe) [verification email]. */
    @PostMapping("/resend-verification")
    public ResponseEntity<Map<String, String>> renvoyerVerification(@Valid @RequestBody RenvoiVerificationRequest request) {
        verificationEmailService.renvoyer(request.email());
        return ResponseEntity.accepted().body(Map.of("message",
                "Si un compte non verifie existe pour cet email, un nouveau code vient d'etre envoye."));
    }
}