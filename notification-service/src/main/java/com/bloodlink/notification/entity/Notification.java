package com.bloodlink.notification.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "notification",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_notification_event_donneur_canal",
                        columnNames = {"event_id", "donneur_id", "canal"}),
                // une seule confirmation par don et par canal [SCRUM-83] (don_id nul pour les autres types : sans effet)
                @UniqueConstraint(name = "uk_notification_don_canal", columnNames = {"don_id", "canal"})})
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** UUID de l'evenement donneurs-trouves : evite de notifier deux fois le meme message [SCRUM-68]. */
    @Column(name = "event_id", length = 64)
    private String eventId;

    /** Nature de la notification (nul pour les lignes anterieures a SCRUM-83, qui sont des demandes urgentes). */
    @Enumerated(EnumType.STRING)
    private TypeNotification type;

    /** Don confirme (type CONFIRMATION_DON) : cle de dedoublonnage metier, une confirmation par don [SCRUM-83]. */
    @Column(name = "don_id")
    private Long donId;

    @Column(nullable = false)
    private Long donneurId;

    @Column(nullable = false)
    private Long demandeId;

    @Enumerated(EnumType.STRING)
    private Canal canal;

    private LocalDateTime dateEnvoi;

    @Enumerated(EnumType.STRING)
    private StatutNotification statut;

    /** Code court de l'echec (jamais d'email ni de telephone) [SCRUM-68]. */
    @Enumerated(EnumType.STRING)
    private MotifEchec motifEchec;

    public Notification() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }

    public TypeNotification getType() { return type; }
    public void setType(TypeNotification type) { this.type = type; }

    public Long getDonId() { return donId; }
    public void setDonId(Long donId) { this.donId = donId; }

    public Long getDonneurId() { return donneurId; }
    public void setDonneurId(Long donneurId) { this.donneurId = donneurId; }

    public Long getDemandeId() { return demandeId; }
    public void setDemandeId(Long demandeId) { this.demandeId = demandeId; }

    public Canal getCanal() { return canal; }
    public void setCanal(Canal canal) { this.canal = canal; }

    public LocalDateTime getDateEnvoi() { return dateEnvoi; }
    public void setDateEnvoi(LocalDateTime dateEnvoi) { this.dateEnvoi = dateEnvoi; }

    public StatutNotification getStatut() { return statut; }
    public void setStatut(StatutNotification statut) { this.statut = statut; }

    public MotifEchec getMotifEchec() { return motifEchec; }
    public void setMotifEchec(MotifEchec motifEchec) { this.motifEchec = motifEchec; }
}
