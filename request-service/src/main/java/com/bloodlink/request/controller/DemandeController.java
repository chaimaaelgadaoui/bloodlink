package com.bloodlink.request.controller;

import com.bloodlink.request.dto.CreerDemandeRequest;
import com.bloodlink.request.dto.DemandeResponse;
import com.bloodlink.request.service.DemandeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/requests")
@RequiredArgsConstructor
public class DemandeController {

    private final DemandeService service;

    @PostMapping
    public ResponseEntity<DemandeResponse> creer(@Valid @RequestBody CreerDemandeRequest req) {
        DemandeResponse created = service.creer(req);
        return ResponseEntity.created(URI.create("/requests/" + created.id())).body(created);
    }

    @GetMapping
    public List<DemandeResponse> listerParCentre(@RequestParam Long centreId) {
        return service.listerParCentre(centreId);
    }
}