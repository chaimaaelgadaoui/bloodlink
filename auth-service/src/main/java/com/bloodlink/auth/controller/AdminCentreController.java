package com.bloodlink.auth.controller;

import com.bloodlink.auth.dto.CompteCentreResponse;
import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.exception.AccesAdminRefuseException;
import com.bloodlink.auth.service.AdminCentreService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Gestion des comptes des centres par l'administrateur [SCRUM-251].
 * Double protection : la gateway verifie le JWT et le role, et ce controleur verifie
 * a nouveau le role ADMIN (en-tete X-User-Role ajoute par la gateway) -> 403 sinon.
 */
@RestController
@RequestMapping("/api/admin/centres")
public class AdminCentreController {

    public static final String HEADER_USER_ROLE = "X-User-Role";

    private final AdminCentreService adminCentreService;

    public AdminCentreController(AdminCentreService adminCentreService) {
        this.adminCentreService = adminCentreService;
    }

    /** Liste des centres : nom, e-mail, actif / desactive. */
    @GetMapping
    public List<CompteCentreResponse> lister(@RequestHeader(value = HEADER_USER_ROLE, required = false) String role) {
        verifierAdmin(role);
        return adminCentreService.lister();
    }

    /** Le centre ne peut plus se connecter ; ses donnees sont conservees. */
    @PatchMapping("/{id}/desactiver")
    public CompteCentreResponse desactiver(@PathVariable Long id,
                                           @RequestHeader(value = HEADER_USER_ROLE, required = false) String role) {
        verifierAdmin(role);
        return adminCentreService.changerStatut(id, false);
    }

    /** Le centre peut de nouveau se connecter. */
    @PatchMapping("/{id}/reactiver")
    public CompteCentreResponse reactiver(@PathVariable Long id,
                                          @RequestHeader(value = HEADER_USER_ROLE, required = false) String role) {
        verifierAdmin(role);
        return adminCentreService.changerStatut(id, true);
    }

    private static void verifierAdmin(String role) {
        if (!Role.ADMIN.name().equals(role)) {
            throw new AccesAdminRefuseException();
        }
    }
}
