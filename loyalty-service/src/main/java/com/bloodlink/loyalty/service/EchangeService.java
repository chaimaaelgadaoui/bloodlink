package com.bloodlink.loyalty.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

import com.bloodlink.loyalty.dto.EchangeEffectueResponse;
import com.bloodlink.loyalty.dto.EchangeResponse;
import com.bloodlink.loyalty.dto.MesPointsResponse;
import com.bloodlink.loyalty.entity.EchangeRecompense;
import com.bloodlink.loyalty.entity.PointsDonneur;
import com.bloodlink.loyalty.entity.Recompense;
import com.bloodlink.loyalty.entity.StatutEchange;
import com.bloodlink.loyalty.exception.ApiException;
import com.bloodlink.loyalty.repository.EchangeRecompenseRepository;
import com.bloodlink.loyalty.repository.PointsDonneurRepository;
import com.bloodlink.loyalty.repository.RecompenseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Echange de points contre une recompense [SCRUM-82], dans UNE transaction :
 * verrou sur la ligne de points du donneur puis sur la recompense (toujours dans cet ordre : pas d'interblocage),
 * controle du stock et du solde, retrait des points ACTUELS seulement (jamais pointsCumules : le niveau ne baisse pas),
 * stock - 1, creation de l'echange avec son code a usage unique. Si une etape echoue, rien n'est modifie.
 */
@Service
public class EchangeService {

    private static final Logger log = LoggerFactory.getLogger(EchangeService.class);

    private static final int ESSAIS_CODE = 10;

    private final PointsDonneurRepository pointsRepository;
    private final RecompenseRepository recompenseRepository;
    private final EchangeRecompenseRepository echangeRepository;
    private final CodeGenerator codeGenerator;
    private final TransactionOperations transaction;

    public EchangeService(PointsDonneurRepository pointsRepository, RecompenseRepository recompenseRepository,
                          EchangeRecompenseRepository echangeRepository, CodeGenerator codeGenerator,
                          TransactionOperations transaction) {
        this.pointsRepository = pointsRepository;
        this.recompenseRepository = recompenseRepository;
        this.echangeRepository = echangeRepository;
        this.codeGenerator = codeGenerator;
        this.transaction = transaction;
    }

    public EchangeEffectueResponse echanger(Long donneurId, Long recompenseId) {
        // 404 avant de prendre le moindre verrou. existsById ne charge AUCUNE entite : une copie chargee ici (par exemple
        // dans le contexte de persistance d'une requete, si open-in-view etait actif) serait reutilisee, perimee, par la
        // lecture verrouillee ci-dessous au lieu de la valeur fraiche lue apres l'attente du verrou.
        if (!recompenseRepository.existsById(recompenseId)) {
            throw recompenseInconnue(recompenseId);
        }

        return transaction.execute(status -> {
            PointsDonneur points = pointsRepository.findByDonneurIdForUpdate(donneurId).orElse(null);
            Recompense recompense = recompenseRepository.trouverPourMiseAJour(recompenseId)
                    .orElseThrow(() -> recompenseInconnue(recompenseId));

            if (recompense.getStockDisponible() <= 0) {
                throw ApiException.conflit("STOCK_EPUISE", "Recompense epuisee : " + recompense.getNom());
            }
            int cout = recompense.getCoutPoints();
            int solde = points == null ? 0 : points.getPointsActuels();
            if (points == null || solde < cout) {
                throw ApiException.conflit("SOLDE_INSUFFISANT",
                        "Solde insuffisant : " + cout + " points requis, " + solde + " disponibles");
            }

            points.setPointsActuels(solde - cout);          // pointsCumules et niveau ne changent jamais ici
            recompense.setStockDisponible(recompense.getStockDisponible() - 1);
            pointsRepository.saveAndFlush(points);
            recompenseRepository.saveAndFlush(recompense);

            EchangeRecompense echange = new EchangeRecompense();
            echange.setDonneurId(donneurId);
            echange.setRecompense(recompense);
            echange.setDateEchange(LocalDateTime.now().truncatedTo(ChronoUnit.MICROS));
            echange.setStatut(StatutEchange.GENERE);
            echange.setCodeUtilisation(codeUnique());
            echange.setPointsDepenses(cout);
            EchangeRecompense enregistre = echangeRepository.saveAndFlush(echange);

            log.info("Echange cree : id={}, donneurId={}, recompenseId={}, -{} points (solde {})",
                    enregistre.getId(), donneurId, recompenseId, cout, points.getPointsActuels());
            return new EchangeEffectueResponse(EchangeResponse.from(enregistre), points.getPointsActuels());
        });
    }

    public List<EchangeResponse> mesEchanges(Long donneurId) {
        return transaction.execute(status ->
                echangeRepository.historique(donneurId).stream().map(EchangeResponse::from).toList());
    }

    public MesPointsResponse mesPoints(Long donneurId) {
        return pointsRepository.findByDonneurId(donneurId).map(MesPointsResponse::from)
                .orElseGet(MesPointsResponse::vide);
    }

    private String codeUnique() {
        for (int i = 0; i < ESSAIS_CODE; i++) {
            String code = codeGenerator.generer();
            if (!echangeRepository.existsByCodeUtilisation(code)) {
                return code;
            }
        }
        throw new IllegalStateException("Impossible de generer un code unique");
    }

    private static ApiException recompenseInconnue(Long id) {
        return ApiException.introuvable("RECOMPENSE_INCONNUE", "Recompense introuvable : " + id);
    }
}
