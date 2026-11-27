package com.bloodlink.auth.controller;

import com.bloodlink.auth.dto.ActivationDeuxFacteursResponse;
import com.bloodlink.auth.dto.CodeDeuxFacteursRequest;
import com.bloodlink.auth.dto.SetupDeuxFacteursResponse;
import com.bloodlink.auth.dto.StatutDeuxFacteursResponse;
import com.bloodlink.auth.dto.DefiRequest;
import com.bloodlink.auth.service.DeuxFacteursService;
import com.bloodlink.auth.service.OtpService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Double authentification par application (TOTP, RFC 6238).
 * Routes protegees par la gateway : le JWT y est verifie et l'identite arrive dans X-User-Id
 * (en-tete que la gateway retire toujours de la requete du client, donc non falsifiable).
 */
@RestController
@RequestMapping("/api/auth/2fa")
public class DeuxFacteursController {

    private final DeuxFacteursService service;
    private final OtpService otpService;

    public DeuxFacteursController(DeuxFacteursService service, OtpService otpService) {
        this.service = service;
        this.otpService = otpService;
    }

    /**
     * 1re connexion (2FA obligatoire) : le mot de passe est bon mais l'appli n'est pas configuree.
     * Route publique (pas encore de JWT) : le defiId, obtenu apres le mot de passe, prouve l'identite.
     * 200 : secret + lien du QR code. 401 si le defi a expire.
     */
    @PostMapping("/setup-connexion")
    public SetupDeuxFacteursResponse setupConnexion(@Valid @RequestBody DefiRequest request) {
        return service.configurerPourConnexion(otpService.utilisateurDuDefiTotp(request.defiId()));
    }

    @GetMapping("/statut")
    public StatutDeuxFacteursResponse statut(@RequestHeader("X-User-Id") Long utilisateurId) {
        return service.statut(utilisateurId);
    }

    /** 200 : secret + lien du QR code. 409 si deja activee. */
    @PostMapping("/setup")
    public SetupDeuxFacteursResponse setup(@RequestHeader("X-User-Id") Long utilisateurId) {
        return service.configurer(utilisateurId);
    }

    /** 200 : 2FA activee + 10 codes de secours. 400 si code faux. */
    @PostMapping("/activer")
    public ActivationDeuxFacteursResponse activer(@RequestHeader("X-User-Id") Long utilisateurId,
                                                  @Valid @RequestBody CodeDeuxFacteursRequest request) {
        return service.activer(utilisateurId, request.code().trim());
    }

    /** 200 : 2FA desactivee (retour au code par e-mail). 400 si code faux. */
    @PostMapping("/desactiver")
    public ResponseEntity<Map<String, String>> desactiver(@RequestHeader("X-User-Id") Long utilisateurId,
                                                          @Valid @RequestBody CodeDeuxFacteursRequest request) {
        service.desactiver(utilisateurId, request.code().trim());
        return ResponseEntity.ok(Map.of("message", "Double authentification desactivee"));
    }
}
