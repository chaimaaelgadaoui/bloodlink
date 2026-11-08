package com.bloodlink.loyalty.controller;

import com.bloodlink.loyalty.dto.CodeResponse;
import com.bloodlink.loyalty.service.CodeService;
import com.bloodlink.loyalty.service.IdentiteService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Verification et utilisation d'un code [SCRUM-82]. Reserve a l'ADMIN, qui agit au nom du partenaire
 * (il n'existe pas de role PARTENAIRE pour l'instant).
 */
@RestController
@RequestMapping("/api/loyalty/codes")
public class CodeController {

    private final CodeService codeService;
    private final IdentiteService identiteService;

    public CodeController(CodeService codeService, IdentiteService identiteService) {
        this.codeService = codeService;
        this.identiteService = identiteService;
    }

    @GetMapping("/{code}")
    public CodeResponse consulter(
            @RequestHeader(value = CatalogueController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CatalogueController.HEADER_USER_ROLE, required = false) String role,
            @PathVariable String code) {
        identiteService.admin(userId, role);
        return codeService.consulter(code);
    }

    @PostMapping("/{code}/utiliser")
    public CodeResponse utiliser(
            @RequestHeader(value = CatalogueController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CatalogueController.HEADER_USER_ROLE, required = false) String role,
            @PathVariable String code) {
        identiteService.admin(userId, role);
        return codeService.utiliser(code);
    }
}
