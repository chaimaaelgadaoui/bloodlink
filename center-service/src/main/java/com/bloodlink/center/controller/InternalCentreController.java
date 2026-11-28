package com.bloodlink.center.controller;

import com.bloodlink.center.dto.CentreInterneRequest;
import com.bloodlink.center.dto.CentreInterneResponse;
import com.bloodlink.center.exception.ApiException;
import com.bloodlink.center.service.CentreInterneService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Routes internes appelees UNIQUEMENT par l'auth-service (administration des centres) [SCRUM-251].
 * La gateway n'expose pas /internal/** ; et par securite, une requete qui porte les en-tetes
 * X-User-* (donc passee par la gateway avec un utilisateur connecte) est refusee (403).
 */
@RestController
@RequestMapping("/internal/centres")
public class InternalCentreController {

    private final CentreInterneService centreInterneService;

    public InternalCentreController(CentreInterneService centreInterneService) {
        this.centreInterneService = centreInterneService;
    }

    @PostMapping
    public ResponseEntity<CentreInterneResponse> creer(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @Valid @RequestBody CentreInterneRequest request) {
        refuserSiAppelExterne(userId, role);
        return ResponseEntity.status(HttpStatus.CREATED).body(centreInterneService.creer(request));
    }

    @GetMapping
    public List<CentreInterneResponse> lister(
            @RequestHeader(value = "X-User-Id", required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String role,
            @RequestParam(value = "utilisateurIds", required = false) List<Long> utilisateurIds) {
        refuserSiAppelExterne(userId, role);
        return centreInterneService.lister(utilisateurIds);
    }

    private static void refuserSiAppelExterne(String userId, String role) {
        if (userId != null || role != null) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Route interne : reservee aux services BloodLink");
        }
    }
}
