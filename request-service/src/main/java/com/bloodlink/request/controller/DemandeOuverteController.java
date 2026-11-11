package com.bloodlink.request.controller;

import com.bloodlink.request.dto.DemandeResponse;
import com.bloodlink.request.service.ExpirationService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class DemandeOuverteController {

    private final ExpirationService expirationService;

    /** Demandes encore proposées aux donneurs (ouvertes et non expirées). */
    @GetMapping("/requests/ouvertes")
    public List<DemandeResponse> demandesOuvertes() {
        return expirationService.demandesProposees(LocalDateTime.now());
    }
}