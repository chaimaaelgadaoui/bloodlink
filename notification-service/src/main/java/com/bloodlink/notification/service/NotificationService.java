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
import com.bloodlink.notification.event.DonneursTrouvesEvent;
import com.bloodlink.notification.event.DonneursTrouvesEvent.DonneurTrouve;
import com.bloodlink.notification.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * Notifie chaque donneur trouve par email et SMS (simule) et trace chaque tentative [SCRUM-68].
 * Un echec (donneur inconnu, contact absent, SMTP refuse) est enregistre en ECHEC et n'interrompt
 * ni les autres donneurs ni le consommateur. Un evenement rejoue ne renvoie rien (eventId + donneur + canal).
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final DonneurContactClient contactClient;
    private final EmailSender emailSender;
    private final SmsSimuleSender smsSender;
    private final NotificationRepository repository;

    public NotificationService(DonneurContactClient contactClient, EmailSender emailSender,
                               SmsSimuleSender smsSender, NotificationRepository repository) {
        this.contactClient = contactClient;
        this.emailSender = emailSender;
        this.smsSender = smsSender;
        this.repository = repository;
    }

    public void traiter(DonneursTrouvesEvent event) {
        if (event == null || blank(event.eventId()) || event.demandeId() == null || event.donneurs() == null) {
            log.warn("Evenement donneurs-trouves ignore : eventId, demandeId ou donneurs manquant");
            return;
        }
        log.info("Evenement {} : {} donneur(s) a notifier pour la demande {}",
                event.eventId(), event.donneurs().size(), event.demandeId());
        for (DonneurTrouve donneur : event.donneurs()) {
            if (donneur == null || donneur.donneurId() == null) {
                continue;
            }
            try {
                traiterDonneur(event, donneur);
            } catch (RuntimeException e) {
                // filet de securite : un donneur en erreur ne bloque pas les suivants
                log.error("Notification du donneur {} impossible ({})", donneur.donneurId(), e.getClass().getSimpleName());
            }
        }
    }

    private void traiterDonneur(DonneursTrouvesEvent event, DonneurTrouve donneur) {
        Long id = donneur.donneurId();
        boolean emailAFaire = !repository.existsByEventIdAndDonneurIdAndCanal(event.eventId(), id, Canal.EMAIL);
        boolean smsAFaire = !repository.existsByEventIdAndDonneurIdAndCanal(event.eventId(), id, Canal.SMS);
        if (!emailAFaire && !smsAFaire) {
            log.info("Evenement {} deja traite pour le donneur {} : ignore", event.eventId(), id);
            return;
        }

        DonneurContact contact = null;
        MotifEchec motifContact = null;
        try {
            // donneurs-trouves porte l'id du COMPTE (voir docs/kafka-events.md)
            Optional<DonneurContact> trouve = contactClient.trouverParCompte(id);
            if (trouve.isPresent()) {
                contact = trouve.get();
            } else {
                motifContact = MotifEchec.DONNEUR_INTROUVABLE;
            }
        } catch (RuntimeException e) {
            // donor-service injoignable, mais aussi toute erreur inattendue : on trace l'echec au lieu de tout perdre
            log.warn("Contact du donneur {} indisponible ({})", id, e.getClass().getSimpleName());
            motifContact = MotifEchec.CONTACT_INDISPONIBLE;
        }

        String groupe = nettoyer(event.groupeSanguin());
        String texte = texte(contact, groupe, donneur.distanceKm());
        if (emailAFaire) {
            envoyerEmail(event, id, contact, motifContact, groupe, texte);
        }
        if (smsAFaire) {
            envoyerSms(event, id, contact, motifContact, texte);
        }
    }

    private void envoyerEmail(DonneursTrouvesEvent event, Long id, DonneurContact contact, MotifEchec motifContact,
                              String groupe, String texte) {
        if (contact == null) {
            enregistrer(event, id, Canal.EMAIL, StatutNotification.ECHEC, motifContact);
        } else if (blank(contact.email())) {
            enregistrer(event, id, Canal.EMAIL, StatutNotification.ECHEC, MotifEchec.EMAIL_ABSENT);
        } else {
            try {
                emailSender.envoyer(contact.email().trim(), "BloodLink - Demande urgente de sang (" + groupe + ")", texte);
                enregistrer(event, id, Canal.EMAIL, StatutNotification.ENVOYEE, null);
            } catch (RuntimeException e) {
                // raison SMTP utile au diagnostic, mais adresses masquees (aucune donnee personnelle dans les logs)
                log.warn("Email au donneur {} non envoye ({} : {})", id, e.getClass().getSimpleName(), raison(e));
                enregistrer(event, id, Canal.EMAIL, StatutNotification.ECHEC, MotifEchec.ENVOI_IMPOSSIBLE);
            }
        }
    }

    private void envoyerSms(DonneursTrouvesEvent event, Long id, DonneurContact contact, MotifEchec motifContact,
                            String texte) {
        if (contact == null) {
            enregistrer(event, id, Canal.SMS, StatutNotification.ECHEC, motifContact);
        } else if (blank(contact.telephone())) {
            enregistrer(event, id, Canal.SMS, StatutNotification.ECHEC, MotifEchec.TELEPHONE_ABSENT);
        } else {
            smsSender.envoyer(contact.telephone(), event.demandeId(), texte);
            enregistrer(event, id, Canal.SMS, StatutNotification.ENVOYEE, null);
        }
    }

    private void enregistrer(DonneursTrouvesEvent event, Long donneurId, Canal canal, StatutNotification statut,
                             MotifEchec motif) {
        Notification n = new Notification();
        n.setEventId(event.eventId());
        n.setType(TypeNotification.DEMANDE_URGENTE);
        n.setDonneurId(donneurId);
        n.setDemandeId(event.demandeId());
        n.setCanal(canal);
        n.setStatut(statut);
        n.setMotifEchec(motif);
        n.setDateEnvoi(LocalDateTime.now());
        try {
            repository.saveAndFlush(n);
        } catch (DataIntegrityViolationException e) {
            // traitement concurrent du meme evenement : la contrainte d'unicite a deja la trace
            log.info("Notification {} du donneur {} deja enregistree", canal, donneurId);
        }
    }

    private static String texte(DonneurContact contact, String groupe, Double distanceKm) {
        String nom = contact == null || blank(contact.nom()) ? "" : " " + nettoyer(contact.nom());
        String distance = distanceKm == null ? "" : String.format(Locale.FRANCE, " a environ %.1f km de chez vous", distanceKm);
        return "Bonjour" + nom + ",\n\n"
                + "Un besoin urgent de sang du groupe " + groupe + " a ete signale" + distance + ".\n"
                + "Si vous etes disponible, ouvrez l'application BloodLink pour repondre.\n\n"
                + "Merci pour votre generosite.\nL'equipe BloodLink";
    }

    /** Message de la cause racine, sans adresse email, sur une ligne et limite a 200 caracteres. */
    static String raison(Throwable e) {
        Throwable racine = e;
        while (racine.getCause() != null && racine.getCause() != racine) {
            racine = racine.getCause();
        }
        String message = racine.getMessage() == null ? racine.getClass().getSimpleName() : racine.getMessage();
        String propre = message.replaceAll("[\\w.+-]+@[\\w.-]+", "***").replaceAll("\\s+", " ").trim();
        return propre.length() > 200 ? propre.substring(0, 200) : propre;
    }

    /** Retire les retours a la ligne (sujet d'email) et limite la longueur. */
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
