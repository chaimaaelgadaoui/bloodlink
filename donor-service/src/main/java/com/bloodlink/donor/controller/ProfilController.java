package com.bloodlink.donor.controller;

import com.bloodlink.donor.dto.DonResponse;
import com.bloodlink.donor.dto.EligibiliteResponse;
import com.bloodlink.donor.dto.ProfilRequest;
import com.bloodlink.donor.dto.ProfilResponse;
import com.bloodlink.donor.service.HistoriqueService;
import com.bloodlink.donor.service.ProfilService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Profil du donneur connecte [SCRUM-62], eligibilite [SCRUM-72] et historique des dons [SCRUM-73].
 * Pas d'id dans l'URL : l'identite vient des en-tetes poses par la gateway,
 * donc un donneur ne voit et ne modifie que SON profil.
 */
@RestController
@RequestMapping("/api/donors/me")
public class ProfilController {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_USER_ROLE = "X-User-Role";

    private final ProfilService profilService;
    private final HistoriqueService historiqueService;
    private final com.bloodlink.donor.service.AuditService auditService;

    public ProfilController(ProfilService profilService, HistoriqueService historiqueService,
                            com.bloodlink.donor.service.AuditService auditService) {
        this.auditService = auditService;
        this.profilService = profilService;
        this.historiqueService = historiqueService;
    }

    /** Consulter mon profil : 200, ou 401 / 403 / 404. */
    @GetMapping
    public ProfilResponse consulter(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role) {
        Long utilisateurId = profilService.verifierDonneur(userId, role);
        return profilService.consulter(utilisateurId);
    }

    /** Creer ou modifier mon profil : 201 (cree) ou 200 (modifie), ou 400 / 401 / 403 / 409. */
    @PutMapping
    public ResponseEntity<ProfilResponse> enregistrer(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role,
            @Valid @RequestBody ProfilRequest request) {
        Long utilisateurId = profilService.verifierDonneur(userId, role);
        ProfilService.Resultat resultat = profilService.enregistrer(utilisateurId, request);
        HttpStatus status = resultat.cree() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(resultat.profil());
    }

    /** Qui a consulte ou modifie mes donnees, le plus recent d'abord : 200, ou 401 / 403 / 404 [SCRUM-109]. */
    @GetMapping("/audit")
    public com.bloodlink.donor.dto.AuditPageResponse monAudit(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "0") int page,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "20") int taille) {
        Long utilisateurId = profilService.verifierDonneur(userId, role);
        return auditService.consulterPourDonneur(profilService.identifierProfil(utilisateurId), page, taille);
    }

    /** Mon eligibilite, calculee a la date du jour : 200, ou 401 / 403 / 404 [SCRUM-72]. */
    @GetMapping("/eligibility")
    public EligibiliteResponse eligibilite(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role) {
        Long utilisateurId = profilService.verifierDonneur(userId, role);
        return EligibiliteResponse.from(profilService.consulterEligibilite(utilisateurId));
    }

    /** Mon historique de dons, du plus recent au plus ancien : 200, ou 401 / 403 / 404 [SCRUM-73]. */
    @GetMapping("/donations")
    public List<DonResponse> donations(
            @RequestHeader(value = HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = HEADER_USER_ROLE, required = false) String role) {
        Long utilisateurId = profilService.verifierDonneur(userId, role);
        return historiqueService.dons(profilService.identifierProfil(utilisateurId));
    }
}