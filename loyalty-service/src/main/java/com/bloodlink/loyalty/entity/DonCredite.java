package com.bloodlink.loyalty.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Trace d'un don dont les points ont ete credites [SCRUM-81]. L'unicite de donId garantit qu'un meme don
 * (evenement recu deux fois, ou republie avec un autre eventId) ne credite qu'une seule fois.
 * Pas de cle etrangere : donId appartient au request-service, donneurId au donor-service.
 */
@Entity
@Table(name = "don_credite",
        uniqueConstraints = @UniqueConstraint(name = "uk_don_credite_don_id", columnNames = "don_id"))
public class DonCredite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "don_id", nullable = false)
    private Long donId;

    /** eventId de l'evenement credite (trace uniquement). */
    @Column(name = "event_id", length = 64)
    private String eventId;

    @Column(name = "donneur_id", nullable = false)
    private Long donneurId;

    @Column(nullable = false)
    private int points;

    @Column(name = "date_traitement", nullable = false)
    private Instant dateTraitement;

    public DonCredite() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getDonId() { return donId; }
    public void setDonId(Long donId) { this.donId = donId; }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }

    public Long getDonneurId() { return donneurId; }
    public void setDonneurId(Long donneurId) { this.donneurId = donneurId; }

    public int getPoints() { return points; }
    public void setPoints(int points) { this.points = points; }

    public Instant getDateTraitement() { return dateTraitement; }
    public void setDateTraitement(Instant dateTraitement) { this.dateTraitement = dateTraitement; }
}
