package com.bloodlink.request.controller;

import com.bloodlink.request.dto.RepondreRequest;
import com.bloodlink.request.dto.ReponseDonneurResponse;
import com.bloodlink.request.service.ReponseService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/requests/{demandeId}/responses")
@RequiredArgsConstructor
public class ReponseController {

    private final ReponseService service;

    @PostMapping
    public ResponseEntity<ReponseDonneurResponse> repondre(@PathVariable Long demandeId,
                                                           @Valid @RequestBody RepondreRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.repondre(demandeId, req));
    }

    @GetMapping
    public List<ReponseDonneurResponse> lister(@PathVariable Long demandeId) {
        return service.lister(demandeId);
    }
}