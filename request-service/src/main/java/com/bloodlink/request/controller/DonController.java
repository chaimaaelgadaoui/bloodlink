package com.bloodlink.request.controller;

import com.bloodlink.request.dto.DonResponse;
import com.bloodlink.request.dto.ValiderDonRequest;
import com.bloodlink.request.service.DonService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class DonController {

    private final DonService service;

    /** Le centre valide un don : PLANIFIE -> VALIDE, puis publication de don-valide. */
    @PostMapping("/dons/{donId}/validation")
    public DonResponse valider(@PathVariable Long donId, @Valid @RequestBody ValiderDonRequest req) {
        return service.valider(donId, req);
    }

    /** Liste des dons d'une demande. */
    @GetMapping("/requests/{demandeId}/dons")
    public List<DonResponse> lister(@PathVariable Long demandeId) {
        return service.listerParDemande(demandeId);
    }
}