package com.bloodlink.center.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.bloodlink.center.entity.DonComptabilise;
import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.event.DonValideEvent;
import com.bloodlink.center.repository.CentreRepository;
import com.bloodlink.center.repository.DonComptabiliseRepository;
import com.bloodlink.center.repository.StockSangRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Ajoute au stock la poche d'un don valide [SCRUM-80].
 * - centre inconnu, groupe invalide, quantite invalide : avertissement (donId, centreId) puis abandon, sans relance ;
 * - stock du groupe absent : ligne creee avec seuil d'alerte 0 ;
 * - anti-doublon sur donId : la trace du don et l'ajout au stock sont dans la meme transaction ;
 * - concurrence : ajout atomique en base (voir StockSangRepository#ajouterPoches).
 */
@Service
public class StockDonService {

    private static final Logger log = LoggerFactory.getLogger(StockDonService.class);

    static final int QUANTITE_MAX = 100000;

    private final CentreRepository centreRepository;
    private final StockSangRepository stockRepository;
    private final DonComptabiliseRepository donRepository;
    private final TransactionOperations transaction;

    public StockDonService(CentreRepository centreRepository, StockSangRepository stockRepository,
                           DonComptabiliseRepository donRepository, TransactionOperations transaction) {
        this.centreRepository = centreRepository;
        this.stockRepository = stockRepository;
        this.donRepository = donRepository;
        this.transaction = transaction;
    }

    /** @return true si le stock a ete augmente, false si l'evenement a ete ignore. */
    public boolean traiter(DonValideEvent event) {
        if (event == null || event.donId() == null || event.centreId() == null) {
            log.warn("don-valide ignore : donId ou centreId manquant");
            return false;
        }
        Long donId = event.donId();
        Long centreId = event.centreId();

        GroupeSanguin groupe = groupe(event.groupeSanguin());
        if (groupe == null) {
            log.warn("don-valide ignore : groupe sanguin invalide (donId={}, centreId={})", donId, centreId);
            return false;
        }
        Integer quantite = event.quantite();
        if (quantite == null || quantite < 1 || quantite > QUANTITE_MAX) {
            log.warn("don-valide ignore : quantite invalide (donId={}, centreId={})", donId, centreId);
            return false;
        }
        // request-service publie l'identifiant utilisateur du centre connecte (Centre.utilisateurId)
        Long centrePk = centreRepository.findByUtilisateurId(centreId).map(c -> c.getId()).orElse(null);
        if (centrePk == null) {
            log.warn("don-valide ignore : centre inconnu (donId={}, centreId={})", donId, centreId);
            return false;
        }
        if (donRepository.existsByDonId(donId)) {
            log.info("don-valide deja comptabilise (donId={}) : ignore", donId);
            return false;
        }

        try {
            transaction.executeWithoutResult(status -> appliquer(event, centrePk, groupe, quantite));
        } catch (DataIntegrityViolationException e) {
            // deux traitements simultanes du meme don : l'unicite de donId n'en laisse passer qu'un (rollback complet)
            if (donRepository.existsByDonId(donId)) {
                log.info("don-valide deja comptabilise (donId={}) : ignore", donId);
                return false;
            }
            throw e;
        }
        log.info("Stock augmente de {} poche(s) : donId={}, centreId={}, groupe={}", quantite, donId, centreId, groupe);
        return true;
    }

    private void appliquer(DonValideEvent event, Long centrePk, GroupeSanguin groupe, int quantite) {
        Instant maintenant = Instant.now().truncatedTo(ChronoUnit.MICROS);
        DonComptabilise trace = new DonComptabilise();
        trace.setDonId(event.donId());
        trace.setEventId(event.eventId());
        trace.setCentreId(centrePk);
        trace.setGroupeSanguin(groupe);
        trace.setQuantite(quantite);
        trace.setDateTraitement(maintenant);
        donRepository.saveAndFlush(trace);
        stockRepository.ajouterPoches(centrePk, groupe.name(), quantite, maintenant);
    }

    private static GroupeSanguin groupe(String valeur) {
        if (valeur == null) {
            return null;
        }
        try {
            return GroupeSanguin.valueOf(valeur.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
