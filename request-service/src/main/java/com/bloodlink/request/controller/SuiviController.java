package com.bloodlink.request.controller;

import com.bloodlink.request.dto.SuiviDemandeResponse;
import com.bloodlink.request.service.SuiviService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class SuiviController {

    private final SuiviService service;

    /** Donneurs notifiés pour la demande et réponse de chacun. */
    @GetMapping("/requests/{demandeId}/donors")
    public SuiviDemandeResponse suivre(@PathVariable Long demandeId) {
        return service.suivre(demandeId);
    }
}