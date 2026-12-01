package com.bloodlink.center.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Stocks", description = "Stock de sang et seuils d'alerte du centre connecte (role CENTRE)")
@RestController
@RequestMapping("/api/stocks/me")
public class StockController {

    private final StockService stockService;

    public StockController(StockService stockService) {
        this.stockService = stockService;
    }

    /** Les stocks saisis de mon centre + nombre de groupes en alerte. */
    @Operation(summary = "Lister les stocks de mon centre et compter les groupes en alerte")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve aux comptes CENTRE", content = @Content)
    @ApiResponse(responseCode = "404", description = "Aucune fiche centre pour ce compte", content = @Content)
    @GetMapping
    public StockListeResponse mesStocks(
            @RequestHeader(value = CentreController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CentreController.HEADER_USER_ROLE, required = false) String role) {
        return stockService.mesStocks(userId, role);
    }

    /** Seulement les groupes en alerte (quantite sous le seuil). */
    @Operation(summary = "Lister les groupes en alerte (quantite sous le seuil)")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve aux comptes CENTRE", content = @Content)
    @ApiResponse(responseCode = "404", description = "Aucune fiche centre pour ce compte", content = @Content)
    @GetMapping("/alertes")
    public List<StockResponse> mesAlertes(
            @RequestHeader(value = CentreController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CentreController.HEADER_USER_ROLE, required = false) String role) {
        return stockService.mesAlertes(userId, role);
    }

    /** Le stock d'un groupe. */
    @Operation(summary = "Consulter le stock d'un groupe sanguin")
    @ApiResponse(responseCode = "200", description = "Succes", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Groupe sanguin invalide", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve aux comptes CENTRE", content = @Content)
    @ApiResponse(responseCode = "404", description = "Aucune fiche centre ou aucun stock saisi pour ce groupe", content = @Content)
    @GetMapping("/{groupe}")
    public StockResponse monStock(
            @RequestHeader(value = CentreController.HEADER_USER_ID, required = false) String userId,
            @RequestHeader(value = CentreController.HEADER_USER_ROLE, required = false) String role,
            @PathVariable GroupeSanguin groupe) {
        return stockService.monStock(userId, role, groupe);
    }

    /** Cree (201) ou remplace (200) quantite et seuil d'un groupe. */
    @Operation(summary = "Creer ou remplacer la quantite et le seuil d'un groupe")
    @ApiResponse(responseCode = "200", description = "Modifie", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "201", description = "Cree", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Donnees ou groupe sanguin invalides", content = @Content)
    @ApiResponse(responseCode = "401", description = "Utilisateur non authentifie", content = @Content)
    @ApiResponse(responseCode = "403", description = "Acces reserve aux comptes CENTRE", content = @Content)
    @ApiResponse(responseCode = "404", description = "Aucune fiche centre pour ce compte", content = @Content)
    @ApiResponse(responseCode = "409", description = "Conflit avec une ressource existante", content = @Content)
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
