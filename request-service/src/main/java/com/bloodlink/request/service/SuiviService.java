package com.bloodlink.request.service;

import com.bloodlink.request.dto.SuiviDemandeResponse;
import com.bloodlink.request.dto.SuiviDonneurResponse;
import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.entity.DonneurNotifie;
import com.bloodlink.request.entity.ReponseDonneur;
import com.bloodlink.request.enums.EtatReponse;
import com.bloodlink.request.event.DonneursTrouvesEvent;
import com.bloodlink.request.repository.DemandeDonRepository;
import com.bloodlink.request.repository.DonneurNotifieRepository;
import com.bloodlink.request.repository.ReponseDonneurRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SuiviService {

    private static final Logger log = LoggerFactory.getLogger(SuiviService.class);

    private final DemandeDonRepository demandeRepository;
    private final DonneurNotifieRepository notifieRepository;
    private final ReponseDonneurRepository reponseRepository;

    /** Appelé quand le matching publie la liste des donneurs trouvés. */
    @Transactional
    public void enregistrerNotifications(DonneursTrouvesEvent event) {
        Optional<DemandeDon> demande = demandeRepository.findById(event.demandeId());
        if (demande.isEmpty()) {
            log.warn("donneurs-trouves ignoré : demande {} inconnue", event.demandeId());
            return;
        }
        int ajoutes = 0;
        if (event.donneurs() != null) {
            for (DonneursTrouvesEvent.DonneurTrouve d : event.donneurs()) {
                if (notifieRepository.existsByDemandeIdAndDonneurId(event.demandeId(), d.donneurId())) {
                    continue; // déjà enregistré : on ne le duplique pas
                }
                notifieRepository.save(DonneurNotifie.builder()
                        .demande(demande.get())
                        .donneurId(d.donneurId())
                        .distanceKm(d.distanceKm())
                        .build());
                ajoutes++;
            }
        }
        log.info("{} donneur(s) notifié(s) enregistré(s) pour la demande {}", ajoutes, event.demandeId());
    }

    /** Le centre voit les donneurs notifiés et la réponse de chacun. */
    @Transactional(readOnly = true)
    public SuiviDemandeResponse suivre(Long demandeId) {
        DemandeDon demande = demandeRepository.findById(demandeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Demande " + demandeId + " introuvable"));

        Map<Long, ReponseDonneur> reponses = reponseRepository.findByDemandeIdOrderByDateReponseDesc(demandeId)
                .stream()
                .collect(Collectors.toMap(ReponseDonneur::getDonneurId, r -> r, (a, b) -> a));

        List<SuiviDonneurResponse> donneurs = new ArrayList<>();
        Set<Long> dejaVus = new HashSet<>();

        for (DonneurNotifie n : notifieRepository.findByDemandeIdOrderByDistanceKmAsc(demandeId)) {
            ReponseDonneur r = reponses.get(n.getDonneurId());
            donneurs.add(new SuiviDonneurResponse(n.getDonneurId(), n.getDistanceKm(), n.getDateNotification(),
                    r == null ? EtatReponse.EN_ATTENTE : EtatReponse.valueOf(r.getReponse().name()),
                    r == null ? null : r.getDateReponse()));
            dejaVus.add(n.getDonneurId());
        }
        // Donneurs qui ont répondu sans avoir été notifiés (ex. réponse spontanée)
        reponses.values().stream()
                .filter(r -> !dejaVus.contains(r.getDonneurId()))
                .sorted(Comparator.comparing(ReponseDonneur::getDonneurId))
                .forEach(r -> donneurs.add(new SuiviDonneurResponse(r.getDonneurId(), null, null,
                        EtatReponse.valueOf(r.getReponse().name()), r.getDateReponse())));

        int confirmes = (int) donneurs.stream().filter(d -> d.etat() == EtatReponse.CONFIRME).count();
        int declines = (int) donneurs.stream().filter(d -> d.etat() == EtatReponse.DECLINE).count();
        int enAttente = (int) donneurs.stream().filter(d -> d.etat() == EtatReponse.EN_ATTENTE).count();

        return new SuiviDemandeResponse(demandeId, demande.getStatut(), dejaVus.size(),
                confirmes, declines, enAttente, donneurs);
    }
}