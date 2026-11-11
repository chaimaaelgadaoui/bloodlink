package com.bloodlink.loyalty.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import com.bloodlink.loyalty.config.LoyaltyProperties;
import com.bloodlink.loyalty.config.NiveauCalculateur;
import com.bloodlink.loyalty.entity.DonCredite;
import com.bloodlink.loyalty.entity.EvenementSortant;
import com.bloodlink.loyalty.entity.NiveauFidelite;
import com.bloodlink.loyalty.entity.PointsDonneur;
import com.bloodlink.loyalty.event.DonValideEvent;
import com.bloodlink.loyalty.event.PointsCreditesEvent;
import com.bloodlink.loyalty.repository.DonCrediteRepository;
import com.bloodlink.loyalty.repository.EvenementSortantRepository;
import com.bloodlink.loyalty.repository.PointsDonneurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;
import tools.jackson.databind.json.JsonMapper;

/**
 * Credite les points d'un don valide et met a jour le niveau [SCRUM-81].
 * - donneur sans ligne de points : creee au premier don ;
 * - anti-doublon sur donId : la trace du don et le credit sont dans la meme transaction ;
 * - concurrence : ligne creee par INSERT ... ON CONFLICT DO NOTHING puis relue avec verrou (FOR UPDATE),
 *   deux dons du meme donneur se traitent donc l'un apres l'autre ;
 * - le niveau est calcule sur les points CUMULES (voir NiveauCalculateur) ;
 * - l'evenement points-credites est ecrit dans la boite d'envoi (outbox) dans la MEME transaction que le credit [SCRUM-83] :
 *   soit les points sont credites ET l'evenement sera publie, soit rien (pas de confirmation perdue ni fantome).
 */
@Service
public class PointsService {

    private static final Logger log = LoggerFactory.getLogger(PointsService.class);

    private final PointsDonneurRepository pointsRepository;
    private final DonCrediteRepository donRepository;
    private final NiveauCalculateur niveauCalculateur;
    private final LoyaltyProperties proprietes;
    private final TransactionOperations transaction;
    private final EvenementSortantRepository outboxRepository;
    private final JsonMapper jsonMapper;

    public PointsService(PointsDonneurRepository pointsRepository, DonCrediteRepository donRepository,
                         NiveauCalculateur niveauCalculateur, LoyaltyProperties proprietes,
                         TransactionOperations transaction, EvenementSortantRepository outboxRepository,
                         JsonMapper jsonMapper) {
        this.pointsRepository = pointsRepository;
        this.donRepository = donRepository;
        this.niveauCalculateur = niveauCalculateur;
        this.proprietes = proprietes;
        this.transaction = transaction;
        this.outboxRepository = outboxRepository;
        this.jsonMapper = jsonMapper;
    }

    /** @return true si des points ont ete credites, false si l'evenement a ete ignore. */
    public boolean traiter(DonValideEvent event) {
        if (event == null || event.donId() == null || event.donneurId() == null) {
            log.warn("don-valide ignore : donId ou donneurId manquant");
            return false;
        }
        Long donId = event.donId();
        Long donneurId = event.donneurId();
        if (donRepository.existsByDonId(donId)) {
            log.info("don-valide deja credite (donId={}) : ignore", donId);
            return false;
        }

        try {
            transaction.executeWithoutResult(status -> appliquer(event));
        } catch (DataIntegrityViolationException e) {
            // deux traitements simultanes du meme don : l'unicite de donId n'en laisse passer qu'un (rollback complet)
            if (donRepository.existsByDonId(donId)) {
                log.info("don-valide deja credite (donId={}) : ignore", donId);
                return false;
            }
            throw e;
        }
        return true;
    }

    private void appliquer(DonValideEvent event) {
        int points = proprietes.pointsParDon();

        DonCredite trace = new DonCredite();
        trace.setDonId(event.donId());
        trace.setEventId(event.eventId());
        trace.setDonneurId(event.donneurId());
        trace.setPoints(points);
        trace.setDateTraitement(Instant.now().truncatedTo(ChronoUnit.MICROS));
        donRepository.saveAndFlush(trace);

        pointsRepository.creerSiAbsent(event.donneurId());
        PointsDonneur p = pointsRepository.findByDonneurIdForUpdate(event.donneurId()).orElseThrow();
        NiveauFidelite avant = p.getNiveau();
        p.setPointsActuels(p.getPointsActuels() + points);
        p.setPointsCumules(p.getPointsCumules() + points);
        p.setNombreDonsTotal(p.getNombreDonsTotal() + 1);
        p.setNiveau(niveauCalculateur.niveauPour(p.getPointsCumules()));
        pointsRepository.saveAndFlush(p);

        PointsCreditesEvent publie = new PointsCreditesEvent(UUID.randomUUID().toString(), event.donId(),
                event.demandeId(), event.donneurId(), points, p.getPointsActuels(), p.getPointsCumules(), p.getNiveau(),
                avant == null ? NiveauFidelite.BRONZE : avant, avant != null && avant != p.getNiveau(),
                LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));
        outboxRepository.saveAndFlush(new EvenementSortant(PointsCreditesEvent.TOPIC, String.valueOf(event.donneurId()),
                jsonMapper.writeValueAsString(publie), Instant.now().truncatedTo(ChronoUnit.MICROS)));

        log.info("Points credites : donId={}, donneurId={}, +{} (solde {}, cumul {}), niveau {}",
                event.donId(), event.donneurId(), points, p.getPointsActuels(), p.getPointsCumules(), p.getNiveau());
        if (avant != null && avant != p.getNiveau()) {
            log.info("Changement de niveau : donneurId={}, {} -> {}", event.donneurId(), avant, p.getNiveau());
        }
    }
}
