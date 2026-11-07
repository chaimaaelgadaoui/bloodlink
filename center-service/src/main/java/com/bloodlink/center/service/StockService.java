package com.bloodlink.center.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

import com.bloodlink.center.dto.StockListeResponse;
import com.bloodlink.center.dto.StockRequest;
import com.bloodlink.center.dto.StockResponse;
import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.entity.StockSang;
import com.bloodlink.center.exception.ApiException;
import com.bloodlink.center.repository.CentreRepository;
import com.bloodlink.center.repository.StockSangRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Stock de sang du centre connecte [SCRUM-67].
 * Le centre est retrouve a partir de X-User-Id (Centre.utilisateurId), jamais depuis l'URL ou le body :
 * un centre ne gere que SON stock. Un groupe est "en alerte" quand quantitePoches &lt; seuilAlerte.
 */
@Service
public class StockService {

    private final CentreService centreService;
    private final CentreRepository centreRepository;
    private final StockSangRepository stockRepository;

    public StockService(CentreService centreService, CentreRepository centreRepository,
                        StockSangRepository stockRepository) {
        this.centreService = centreService;
        this.centreRepository = centreRepository;
        this.stockRepository = stockRepository;
    }

    /** Resultat d'un PUT : le stock + s'il vient d'etre cree (201) ou remplace (200). */
    public record Resultat(StockResponse stock, boolean cree) {
    }

    /** Identite CENTRE (401 / 403) puis fiche du centre (404 si pas encore creee). */
    private Centre centreConnecte(String userIdHeader, String roleHeader) {
        Long utilisateurId = centreService.verifierCentre(userIdHeader, roleHeader);
        return centreRepository.findByUtilisateurId(utilisateurId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "Aucune fiche centre pour ce compte : creez d'abord la fiche du centre"));
    }

    private static final Comparator<StockSang> PAR_GROUPE = Comparator.comparing(StockSang::getGroupeSanguin);

    private List<StockResponse> stocksTries(Long centreId) {
        return stockRepository.findByCentreId(centreId).stream().sorted(PAR_GROUPE).map(StockResponse::from).toList();
    }

    /** GET /api/stocks/me. */
    @Transactional(readOnly = true)
    public StockListeResponse mesStocks(String userId, String role) {
        List<StockResponse> stocks = stocksTries(centreConnecte(userId, role).getId());
        return new StockListeResponse((int) stocks.stream().filter(StockResponse::enAlerte).count(), stocks);
    }

    /** GET /api/stocks/me/alertes : seulement les groupes sous leur seuil. */
    @Transactional(readOnly = true)
    public List<StockResponse> mesAlertes(String userId, String role) {
        return stocksTries(centreConnecte(userId, role).getId()).stream().filter(StockResponse::enAlerte).toList();
    }

    /** GET /api/stocks/me/{groupe}. */
    @Transactional(readOnly = true)
    public StockResponse monStock(String userId, String role, GroupeSanguin groupe) {
        Centre centre = centreConnecte(userId, role);
        return stockRepository.findByCentreIdAndGroupeSanguin(centre.getId(), groupe)
                .map(StockResponse::from)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Aucun stock saisi pour le groupe " + groupe));
    }

    /** PUT /api/stocks/me/{groupe} : cree le stock du groupe, ou remplace quantite et seuil. */
    @Transactional
    public Resultat definir(String userId, String role, GroupeSanguin groupe, StockRequest request) {
        Centre centre = centreConnecte(userId, role);
        StockSang stock = stockRepository.findByCentreIdAndGroupeSanguin(centre.getId(), groupe).orElse(null);
        boolean cree = stock == null;
        if (cree) {
            stock = new StockSang();
            stock.setCentre(centre);
            stock.setGroupeSanguin(groupe);
        }
        stock.setQuantitePoches(request.quantitePoches());
        stock.setSeuilAlerte(request.seuilAlerte());
        stock.setDateMAJ(Instant.now().truncatedTo(ChronoUnit.MICROS));
        return new Resultat(StockResponse.from(stockRepository.saveAndFlush(stock)), cree);
    }
}
