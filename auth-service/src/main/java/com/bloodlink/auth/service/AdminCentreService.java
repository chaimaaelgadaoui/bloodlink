package com.bloodlink.auth.service;

import com.bloodlink.auth.client.CentreClient;
import com.bloodlink.auth.client.CentreClient.FicheCentre;
import com.bloodlink.auth.dto.CompteCentreResponse;
import com.bloodlink.auth.dto.CreationCentreRequest;
import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.event.CentreStatutChange;
import com.bloodlink.auth.exception.CompteCentreIntrouvableException;
import com.bloodlink.auth.exception.EmailDejaUtiliseException;
import com.bloodlink.auth.exception.ServiceCentreIndisponibleException;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Gestion des comptes des centres par l'administrateur [SCRUM-251]. */
@Service
public class AdminCentreService {

    private static final Logger log = LoggerFactory.getLogger(AdminCentreService.class);
    private static final SecureRandom ALEATOIRE = new SecureRandom();

    private final UtilisateurRepository utilisateurRepository;
    private final PasswordEncoder passwordEncoder;
    private final CentreClient centreClient;
    private final ActivationCompteService activationCompteService;
    private final ApplicationEventPublisher evenements;

    public AdminCentreService(UtilisateurRepository utilisateurRepository,
                              PasswordEncoder passwordEncoder,
                              CentreClient centreClient,
                              ActivationCompteService activationCompteService,
                              ApplicationEventPublisher evenements) {
        this.utilisateurRepository = utilisateurRepository;
        this.passwordEncoder = passwordEncoder;
        this.centreClient = centreClient;
        this.activationCompteService = activationCompteService;
        this.evenements = evenements;
    }

    /** Tous les comptes CENTRE (actifs et desactives), avec la ville et l'adresse de leur fiche. */
    @Transactional(readOnly = true)
    public List<CompteCentreResponse> lister() {
        List<Utilisateur> centres = utilisateurRepository.findByRoleOrderByNomAsc(Role.CENTRE);
        Map<Long, FicheCentre> fiches = lireFichesSansBloquer(centres.stream().map(Utilisateur::getId).toList());
        return centres.stream()
                .map(u -> CompteCentreResponse.depuis(u, fiches.get(u.getId())))
                .toList();
    }

    /**
     * Cree le compte CENTRE + sa fiche, puis envoie le lien d'activation.
     * Le mot de passe initial est aleatoire et jete : personne ne le connait, le centre choisira le sien.
     * Si le center-service echoue, la transaction est annulee : aucun compte a moitie cree.
     */
    @Transactional
    public CompteCentreResponse creer(CreationCentreRequest request) {
        String email = request.email().trim().toLowerCase();
        if (utilisateurRepository.existsByEmail(email)) {
            throw new EmailDejaUtiliseException(email);
        }

        Utilisateur centre = new Utilisateur();
        centre.setNom(request.nom().trim());
        centre.setEmail(email);
        centre.setMotDePasse(passwordEncoder.encode(motDePasseInutilisable()));
        centre.setRole(Role.CENTRE);
        centre.setEmailVerifie(false); // inutilisable tant que le centre n'a pas choisi son mot de passe
        centre.setActif(true);
        Utilisateur sauvegarde = utilisateurRepository.save(centre);

        FicheCentre fiche = new FicheCentre(sauvegarde.getId(), request.nom().trim(), request.adresse().trim(),
                request.ville().trim(), request.latitude(), request.longitude(), request.telephone());
        try {
            centreClient.creerFiche(fiche);
        } catch (RuntimeException e) {
            log.warn("Creation de la fiche du centre impossible : {}", e.getMessage());
            throw new ServiceCentreIndisponibleException(e); // annule aussi le compte
        }

        activationCompteService.envoyerLien(sauvegarde);
        log.info("Compte centre {} cree par l'administrateur", sauvegarde.getId());
        return CompteCentreResponse.depuis(sauvegarde, fiche);
    }

    /** Nouveau lien d'activation, si le centre n'a pas encore choisi son mot de passe. */
    @Transactional
    public void renvoyerActivation(Long id) {
        Utilisateur centre = centre(id);
        if (centre.isEmailVerifie()) {
            return; // compte deja active : rien a renvoyer
        }
        activationCompteService.envoyerLien(centre);
    }

    /**
     * Desactive (false) ou reactive (true). Rien n'est supprime : les donnees restent.
     * Le center-service est prevenu par le topic centre-statut, publie apres le commit (CentreStatutProducer) :
     * un centre desactive disparait des reserves publiques.
     */
    @Transactional
    public CompteCentreResponse changerStatut(Long id, boolean actif) {
        Utilisateur centre = centre(id);
        centre.setActif(actif);
        Utilisateur sauvegarde = utilisateurRepository.save(centre);
        log.info("Compte centre {} {} par l'administrateur", id, actif ? "reactive" : "desactive");
        evenements.publishEvent(new CentreStatutChange(id, actif, Instant.now().truncatedTo(ChronoUnit.MILLIS)));
        return CompteCentreResponse.depuis(sauvegarde, lireFichesSansBloquer(List.of(id)).get(id));
    }

    private Utilisateur centre(Long id) {
        return utilisateurRepository.findById(id)
                .filter(u -> u.getRole() == Role.CENTRE) // l'admin ne gere ici que les centres
                .orElseThrow(() -> new CompteCentreIntrouvableException(id));
    }

    /** La liste reste affichee meme si le center-service est arrete (sans ville / adresse). */
    private Map<Long, FicheCentre> lireFichesSansBloquer(List<Long> ids) {
        try {
            return centreClient.lireFiches(ids).stream()
                    .collect(Collectors.toMap(FicheCentre::utilisateurId, Function.identity(), (a, b) -> a));
        } catch (RuntimeException e) {
            log.warn("Fiches des centres indisponibles : {}", e.getMessage());
            return java.util.Collections.emptyMap();
        }
    }

    private static String motDePasseInutilisable() {
        byte[] octets = new byte[32];
        ALEATOIRE.nextBytes(octets);
        return Base64.getEncoder().encodeToString(octets);
    }
}
