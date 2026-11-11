package com.bloodlink.center.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Trace d'un don deja ajoute au stock [SCRUM-80]. L'unicite de donId garantit qu'un meme don
 * (evenement don-valide recu deux fois, ou republie avec un autre eventId) n'ajoute qu'une seule fois.
 * Pas de cle etrangere : donId appartient au request-service, centreId est un simple identifiant.
 */
@Entity
@Table(name = "don_comptabilise",
        uniqueConstraints = @UniqueConstraint(name = "uk_don_comptabilise_don_id", columnNames = "don_id"))
public class DonComptabilise {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "don_id", nullable = false)
    private Long donId;

    /** eventId de l'evenement qui a ete comptabilise (trace uniquement). */
    @Column(name = "event_id", length = 64)
    private String eventId;

    @Column(name = "centre_id", nullable = false)
    private Long centreId;

    @Enumerated(EnumType.STRING)
    @Column(name = "groupe_sanguin", nullable = false)
    private GroupeSanguin groupeSanguin;

    @Column(nullable = false)
    private int quantite;

    @Column(name = "date_traitement", nullable = false)
    private Instant dateTraitement;

    public DonComptabilise() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getDonId() { return donId; }
    public void setDonId(Long donId) { this.donId = donId; }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }

    public Long getCentreId() { return centreId; }
    public void setCentreId(Long centreId) { this.centreId = centreId; }

    public GroupeSanguin getGroupeSanguin() { return groupeSanguin; }
    public void setGroupeSanguin(GroupeSanguin groupeSanguin) { this.groupeSanguin = groupeSanguin; }

    public int getQuantite() { return quantite; }
    public void setQuantite(int quantite) { this.quantite = quantite; }

    public Instant getDateTraitement() { return dateTraitement; }
    public void setDateTraitement(Instant dateTraitement) { this.dateTraitement = dateTraitement; }
}
