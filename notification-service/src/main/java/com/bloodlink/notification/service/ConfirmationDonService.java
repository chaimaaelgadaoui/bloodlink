package com.bloodlink.notification.service;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

import com.bloodlink.notification.client.DonneurContact;
import com.bloodlink.notification.client.DonneurContactClient;
import com.bloodlink.notification.entity.Canal;
import com.bloodlink.notification.entity.MotifEchec;
import com.bloodlink.notification.entity.Notification;
import com.bloodlink.notification.entity.StatutNotification;
import com.bloodlink.notification.entity.TypeNotification;
import com.bloodlink.notification.event.PointsCreditesEvent;
import com.bloodlink.notification.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Email de confirmation d'un don valide, avec les points gagnes [SCRUM-83].
 * - declenche par l'evenement points-credites (publie APRES le credit : les valeurs sont celles du loyalty-service) ;
 * - une seule confirmation par donId (controle prealable + unicite en base) ;
 * - un echec (contact introuvable, adresse absente, SMTP refuse) est enregistre en ECHEC, sans relance et sans
 *   interrompre le consommateur ; l'email et le telephone ne sont jamais stockes ni journalises.
 */
@Service
public class ConfirmationDonService {

    private static final Logger log = LoggerFactory.getLogger(ConfirmationDonService.class);

    private final DonneurContactClient contactClient;
    private final EmailSender emailSender;
    private final NotificationRepository repository;

    public ConfirmationDonService(DonneurContactClient contactClient, EmailSender emailSender,
                                  NotificationRepository repository) {
        this.contactClient = contactClient;
        this.emailSender = emailSender;
        this.repository = repository;
    }

    /** @return true si une confirmation a ete envoyee, false si elle a ete ignoree ou a echoue. */
    public boolean traiter(PointsCreditesEvent event) {
        if (event == null || event.donId() == null || event.donneurId() == null || event.demandeId() == null
                || blank(event.eventId())) {
            log.warn("points-credites ignore : eventId, donId, donneurId ou demandeId manquant");
            return false;
        }
        if (repository.existsByDonIdAndCanal(event.donId(), Canal.EMAIL)) {
            log.info("Confirmation deja traitee pour le don {} : ignore", event.donId());
            return false;
        }

        DonneurContact contact = null;
        MotifEchec motif = null;
        try {
            // points-credites porte l'id du PROFIL donneur (voir docs/kafka-events.md)
            Optional<DonneurContact> trouve = contactClient.trouverParProfil(event.donneurId());
            if (trouve.isPresent()) {
                contact = trouve.get();
            } else {
                motif = MotifEchec.DONNEUR_INTROUVABLE;
            }
        } catch (RuntimeException e) {
            log.warn("Contact du donneur {} indisponible ({})", event.donneurId(), e.getClass().getSimpleName());
            motif = MotifEchec.CONTACT_INDISPONIBLE;
        }

        if (contact != null && blank(contact.email())) {
            motif = MotifEchec.EMAIL_ABSENT;
        }
        if (motif == null) {
            try {
                emailSender.envoyer(contact.email().trim(), sujet(), texte(contact, event));
            } catch (RuntimeException e) {
                // raison SMTP utile au diagnostic, adresses masquees
                log.warn("Confirmation du don {} non envoyee ({} : {})", event.donId(), e.getClass().getSimpleName(),
                        NotificationService.raison(e));
                motif = MotifEchec.ENVOI_IMPOSSIBLE;
            }
        }

        boolean envoyee = motif == null;
        enregistrer(event, envoyee ? StatutNotification.ENVOYEE : StatutNotification.ECHEC, motif);
        if (envoyee) {
            log.info("Confirmation envoyee : donId={}, donneurId={}, +{} points, niveau {}{}", event.donId(),
                    event.donneurId(), event.pointsGagnes(), event.niveau(), event.niveauChange() ? " (nouveau)" : "");
        }
        return envoyee;
    }

    private void enregistrer(PointsCreditesEvent event, StatutNotification statut, MotifEchec motif) {
        Notification n = new Notification();
        n.setType(TypeNotification.CONFIRMATION_DON);
        n.setDonId(event.donId());
        n.setEventId(event.eventId());
        n.setDonneurId(event.donneurId());
        n.setDemandeId(event.demandeId());
        n.setCanal(Canal.EMAIL);
        n.setStatut(statut);
        n.setMotifEchec(motif);
        n.setDateEnvoi(LocalDateTime.now());
        try {
            repository.saveAndFlush(n);
        } catch (DataIntegrityViolationException e) {
            // traitement concurrent du meme don : l'unicite (don_id, canal) a deja la trace
            log.info("Confirmation du don {} deja enregistree", event.donId());
        }
    }

    static String sujet() {
        return "BloodLink - Merci ! Votre don est valide";
    }

    static String texte(DonneurContact contact, PointsCreditesEvent e) {
        String nom = contact == null || blank(contact.nom()) ? "" : " " + nettoyer(contact.nom());
        String niveau = libelleNiveau(e.niveau());
        StringBuilder corps = new StringBuilder("Bonjour").append(nom).append(",\n\n")
                .append("Votre don a bien ete valide : merci pour votre generosite, vous aidez a sauver des vies !\n\n")
                .append("Vous avez gagne ").append(e.pointsGagnes()).append(e.pointsGagnes() > 1 ? " points" : " point").append(".\n")
                .append("Votre solde est maintenant de ").append(e.pointsActuels())
                .append(e.pointsActuels() > 1 ? " points" : " point").append(".\n")
                .append("Votre niveau : ").append(niveau).append(".\n");
        if (e.niveauChange()) {
            corps.append("\nFelicitations ! Vous passez au niveau ").append(niveau).append(" !\n");
        }
        return corps.append("\nL'equipe BloodLink").toString();
    }

    /** BRONZE -> Bronze, ARGENT -> Argent, OR -> Or (valeur inconnue : reprise nettoyee). */
    static String libelleNiveau(String niveau) {
        String propre = nettoyer(niveau);
        if (propre.isEmpty()) {
            return "Bronze";
        }
        return propre.substring(0, 1).toUpperCase(Locale.ROOT) + propre.substring(1).toLowerCase(Locale.ROOT);
    }

    /** Retire les retours a la ligne et limite la longueur. */
    private static String nettoyer(String valeur) {
        if (valeur == null) {
            return "";
        }
        String propre = valeur.replaceAll("[\\r\\n]+", " ").trim();
        return propre.length() > 60 ? propre.substring(0, 60) : propre;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
