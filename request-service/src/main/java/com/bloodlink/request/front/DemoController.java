package com.bloodlink.request.front;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;

import com.bloodlink.request.client.CentreClient;
import com.bloodlink.request.dto.CreerDemandeRequest;
import com.bloodlink.request.dto.DemandeResponse;
import com.bloodlink.request.security.IdentiteResolver;
import com.bloodlink.request.service.DemandeService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Bouton de demo [SCRUM-93] : cree en un clic une demande CRITIQUE O- de 2 poches,
 * a la position du centre, qui expire dans 24 h.
 * N'existe QUE avec le profil Spring "demo" : sans ce profil, Spring ne cree pas ce bean
 * et l'URL repond 404 (jamais actif en production).
 */
@Profile("demo")
@RestController
@RequestMapping("/api/demo")
@RequiredArgsConstructor
public class DemoController {

    private final IdentiteResolver identite;
    private final DemandeService demandeService;
    private final CentreClient centreClient;

    @PostMapping("/demande-urgente")
    public ResponseEntity<Map<String, Object>> lancerDemo(
            @RequestHeader(value = "Authorization", required = false) String auth) {
        var centre = identite.exiger(auth, "CENTRE");
        Optional<CentreClient.Position> position = centreClient.positionDuCentre(centre.id());

        DemandeResponse creee = demandeService.creer(new CreerDemandeRequest(
                centre.id(),
                FrontMapper.groupe("O-"),
                2,
                FrontMapper.urgence("CRITIQUE"),
                position.map(CentreClient.Position::latitude).orElse(null),
                position.map(CentreClient.Position::longitude).orElse(null),
                LocalDateTime.now().plusHours(24)));

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "demandeId", creee.id(),
                "message", "Demande de demo creee : CRITIQUE O-, 2 poches, expire dans 24 h"));
    }
}