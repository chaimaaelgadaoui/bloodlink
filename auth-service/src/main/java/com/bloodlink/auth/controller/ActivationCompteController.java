package com.bloodlink.auth.controller;

import com.bloodlink.auth.dto.ActivationCompteRequest;
import com.bloodlink.auth.service.ActivationCompteService;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Route publique : le centre choisit son mot de passe avec le lien recu par e-mail [SCRUM-251]. */
@RestController
@RequestMapping("/api/auth")
public class ActivationCompteController {

    private final ActivationCompteService activationCompteService;

    public ActivationCompteController(ActivationCompteService activationCompteService) {
        this.activationCompteService = activationCompteService;
    }

    /** 200 si le lien est valable ; 400 si le lien est invalide, deja utilise ou expire. */
    @PostMapping("/activer-compte")
    public Map<String, String> activer(@Valid @RequestBody ActivationCompteRequest request) {
        activationCompteService.activer(request.token(), request.password());
        return Map.of("message", "Compte active : vous pouvez maintenant vous connecter");
    }
}
