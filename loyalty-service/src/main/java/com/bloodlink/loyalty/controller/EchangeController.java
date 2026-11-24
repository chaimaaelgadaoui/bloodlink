package com.bloodlink.loyalty.controller;

import java.util.List;

import com.bloodlink.loyalty.dto.EchangeEffectueResponse;
import com.bloodlink.loyalty.dto.EchangeRequest;
import com.bloodlink.loyalty.dto.EchangeResponse;
import com.bloodlink.loyalty.dto.MesPointsResponse;
import com.bloodlink.loyalty.service.EchangeService;
import com.bloodlink.loyalty.service.IdentiteService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Points et echanges du donneur connecte [SCRUM-82]. Role DONNEUR ; le profil donneur est resolu via le donor-service. */
@RestController
@RequestMapping("/api/loyalty")
public class EchangeController {

    private final EchangeService echangeService;
    private final IdentiteService identiteService;

    public EchangeController(EchangeService echangeService, IdentiteService identiteService) {
        this.echangeService = echangeService;
        this.identiteService = identiteService;
    }

    @GetMapping("/mes-points")
    public MesPointsResponse mesPoints(
            @RequestHeader(value = CatalogueController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CatalogueController.HEADER_USER_ROLE, required = false) String role) {
        return echangeService.mesPoints(identiteService.donneurId(userId, role));
    }

    @PostMapping("/echanges")
    @ResponseStatus(HttpStatus.CREATED)
    public EchangeEffectueResponse echanger(
            @RequestHeader(value = CatalogueController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CatalogueController.HEADER_USER_ROLE, required = false) String role,
            @Valid @RequestBody EchangeRequest request) {
        return echangeService.echanger(identiteService.donneurId(userId, role), request.recompenseId());
    }

    @GetMapping("/mes-echanges")
    public List<EchangeResponse> mesEchanges(
            @RequestHeader(value = CatalogueController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CatalogueController.HEADER_USER_ROLE, required = false) String role) {
        return echangeService.mesEchanges(identiteService.donneurId(userId, role));
    }
}
