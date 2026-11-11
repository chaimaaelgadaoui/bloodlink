package com.bloodlink.center.controller;

import java.util.List;

import com.bloodlink.center.dto.StockListeResponse;
import com.bloodlink.center.dto.StockRequest;
import com.bloodlink.center.dto.StockResponse;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.service.StockService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Stock de sang du centre connecte [SCRUM-67]. Reserve au role CENTRE (X-User-Id / X-User-Role de la gateway). */
@RestController
@RequestMapping("/api/stocks/me")
public class StockController {

    private final StockService stockService;

    public StockController(StockService stockService) {
        this.stockService = stockService;
    }

    /** Les stocks saisis de mon centre + nombre de groupes en alerte. */
    @GetMapping
    public StockListeResponse mesStocks(
            @RequestHeader(value = CentreController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CentreController.HEADER_USER_ROLE, required = false) String role) {
        return stockService.mesStocks(userId, role);
    }

    /** Seulement les groupes en alerte (quantite sous le seuil). */
    @GetMapping("/alertes")
    public List<StockResponse> mesAlertes(
            @RequestHeader(value = CentreController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CentreController.HEADER_USER_ROLE, required = false) String role) {
        return stockService.mesAlertes(userId, role);
    }

    /** Le stock d'un groupe. */
    @GetMapping("/{groupe}")
    public StockResponse monStock(
            @RequestHeader(value = CentreController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CentreController.HEADER_USER_ROLE, required = false) String role,
            @PathVariable GroupeSanguin groupe) {
        return stockService.monStock(userId, role, groupe);
    }

    /** Cree (201) ou remplace (200) quantite et seuil d'un groupe. */
    @PutMapping("/{groupe}")
    public ResponseEntity<StockResponse> definir(
            @RequestHeader(value = CentreController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CentreController.HEADER_USER_ROLE, required = false) String role,
            @PathVariable GroupeSanguin groupe,
            @Valid @RequestBody StockRequest request) {
        StockService.Resultat resultat = stockService.definir(userId, role, groupe, request);
        return ResponseEntity.status(resultat.cree() ? HttpStatus.CREATED : HttpStatus.OK).body(resultat.stock());
    }
}
