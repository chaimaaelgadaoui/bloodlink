package com.bloodlink.donor.service;

import com.bloodlink.donor.entity.DonHistorique;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.event.DonValideEvent;
import com.bloodlink.donor.repository.DonHistoriqueRepository;
import com.bloodlink.donor.repository.DonneurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Traite un don valide (evenement don-valide) [SCRUM-73] :
 * met a jour dateDernierDon, recalcule l'eligibilite (-> NON_ELIGIBLE) et ajoute le don a l'historique.
 */
@Service
public class DonValideService {

    private static final Logger log = LoggerFactory.getLogger(DonValideService.class);

    /** Ce qui a ete fait avec l'evenement. */
    public enum Resultat { TRAITE, DOUBLON, DONNEUR_INCONNU, INVALIDE }

    private final DonneurRepository donneurRepository;
    private final DonHistoriqueRepository historiqueRepository;
    private final EligibiliteCalculateur eligibiliteCalculateur;

    public DonValideService(DonneurRepository donneurRepository,
                            DonHistoriqueRepository historiqueRepository,
                            EligibiliteCalculateur eligibiliteCalculateur) {
        this.donneurRepository = donneurRepository;
        this.historiqueRepository = historiqueRepository;
        this.eligibiliteCalculateur = eligibiliteCalculateur;
    }

    @Transactional
    public Resultat traiter(DonValideEvent event, LocalDate aujourdhui) {
        // 1. Message incomplet : on ne peut rien en faire
        if (event == null || event.donId() == null || event.donneurId() == null || event.dateDon() == null) {
            log.warn("don-valide ignore : evenement incomplet {}", event);
            return Resultat.INVALIDE;
        }

        // 2. Anti-doublon : Kafka peut livrer le meme message plusieurs fois
        if (historiqueRepository.existsByDonId(event.donId())) {
            log.info("don-valide ignore : le don {} est deja dans l'historique (doublon)", event.donId());
            return Resultat.DOUBLON;
        }

        // 3. donneurId = id du COMPTE (auth-service), comme dans tout BloodLink (request-service, loyalty-service)
        Optional<Donneur> trouve = donneurRepository.findByUtilisateurId(event.donneurId());
        if (trouve.isEmpty()) {
            log.warn("don-valide ignore : donneur {} introuvable (don {})", event.donneurId(), event.donId());
            return Resultat.DONNEUR_INCONNU;
        }
        Donneur donneur = trouve.get();

        // 4. Date du dernier don : seulement si ce don est plus recent (messages dans le desordre)
        LocalDate dateDuDon = event.dateDon().toLocalDate();
        if (donneur.getDateDernierDon() == null || dateDuDon.isAfter(donneur.getDateDernierDon())) {
            donneur.setDateDernierDon(dateDuDon);
        }

        // 5. Recalcul de l'eligibilite avec les regles de SCRUM-72 -> NON_ELIGIBLE pendant le delai
        String statut = eligibiliteCalculateur.calculer(donneur, aujourdhui).statut();
        donneur.setStatutEligibilite(statut);
        donneurRepository.save(donneur);

        // 6. Ajout a l'historique
        DonHistorique historique = new DonHistorique();
        historique.setDonId(event.donId());
        historique.setDonneurId(donneur.getId());
        historique.setDemandeId(event.demandeId());
        historique.setCentreId(event.centreId());
        historique.setGroupeSanguin(event.groupeSanguin());
        historique.setQuantite(event.quantite());
        historique.setDateDon(event.dateDon());
        historiqueRepository.save(historique);

        log.info("Don {} enregistre pour le donneur {} : dateDernierDon={}, statut={}",
                event.donId(), donneur.getId(), donneur.getDateDernierDon(), statut);
        return Resultat.TRAITE;
    }
}