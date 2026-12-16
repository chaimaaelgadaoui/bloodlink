package com.bloodlink.center.controller;

import java.util.List;

import com.bloodlink.center.dto.ReserveCentreResponse;
import com.bloodlink.center.service.ReserveService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Reserves publiques : accessibles sans connexion, aucune donnee personnelle. */
@Tag(name = "Reserves publiques", description = "Niveau des reserves de chaque centre, sans connexion")
@RestController
@RequestMapping("/api/public/reserves")
public class ReserveController {

    private final ReserveService reserveService;

    public ReserveController(ReserveService reserveService) {
        this.reserveService = reserveService;
    }

    @Operation(summary = "Reserves de tous les centres (public)")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @GetMapping
    public List<ReserveCentreResponse> reserves() {
        return reserveService.reservesPubliques();
    }
}
