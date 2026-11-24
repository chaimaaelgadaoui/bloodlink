package com.bloodlink.auth.controller;

import com.bloodlink.auth.dto.AuthResponse;
import com.bloodlink.auth.dto.LoginRequest;
import com.bloodlink.auth.dto.OtpDefiResponse;
import com.bloodlink.auth.dto.RenvoyerOtpRequest;
import com.bloodlink.auth.dto.VerifierOtpRequest;
import com.bloodlink.auth.dto.RegisterRequest;
import com.bloodlink.auth.dto.UtilisateurResponse;
import com.bloodlink.auth.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    /** Inscription : 201 si OK, 400 si donnees invalides, 409 si email deja pris, 403 si role ADMIN. */
    @PostMapping("/register")
    public ResponseEntity<UtilisateurResponse> register(@Valid @RequestBody RegisterRequest request) {
        UtilisateurResponse reponse = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(reponse);
    }

    /** Connexion, etape 1 : 200 + defi OTP si le mot de passe est bon, 401 sinon. */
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
}