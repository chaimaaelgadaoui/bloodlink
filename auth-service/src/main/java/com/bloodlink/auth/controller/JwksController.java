package com.bloodlink.auth.controller;

import com.bloodlink.auth.service.JwtService;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * [RS256] Publie la cle PUBLIQUE des jetons au format JWKS (RFC 7517), comme un fournisseur OIDC
 * (Keycloak, Entra ID...). Accessible sans connexion : elle ne permet que de VERIFIER un jeton.
 * La cle privee n'est jamais exposee.
 */
@RestController
@RequestMapping("/api/auth")
public class JwksController {

    private final JwtService jwtService;

    public JwksController(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @GetMapping("/.well-known/jwks.json")
    public ResponseEntity<Map<String, Object>> jwks() {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .body(jwtService.jwks());
    }
}
