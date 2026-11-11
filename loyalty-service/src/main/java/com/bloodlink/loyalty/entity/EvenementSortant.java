package com.bloodlink.loyalty.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Boite d'envoi transactionnelle (outbox) [SCRUM-83] : l'evenement a publier est ecrit dans la MEME transaction que
 * le credit des points, puis envoye a Kafka par {@code PublicationOutbox}. Si Kafka est indisponible, la ligne reste
 * en attente (publieLe nul) et sera reessayee : le credit n'est jamais publie "a moitie".
 */
@Entity
@Table(name = "evenement_sortant")
public class EvenementSortant {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String topic;

    /** Cle du message Kafka. */
    @Column(name = "cle", nullable = false)
    private String cle;

    @Column(nullable = false, columnDefinition = "text")
    private String payload;

    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;

    /** Nul tant que Kafka n'a pas accuse reception. */
    @Column(name = "publie_le")
    private Instant publieLe;

    @Column(nullable = false, columnDefinition = "integer not null default 0")
    private int tentatives;

    public EvenementSortant() {
    }

    public EvenementSortant(String topic, String cle, String payload, Instant creeLe) {
        this.topic = topic;
        this.cle = cle;
        this.payload = payload;
        this.creeLe = creeLe;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getTopic() { return topic; }
    public void setTopic(String topic) { this.topic = topic; }

    public String getCle() { return cle; }
    public void setCle(String cle) { this.cle = cle; }

    public String getPayload() { return payload; }
    public void setPayload(String payload) { this.payload = payload; }

    public Instant getCreeLe() { return creeLe; }
    public void setCreeLe(Instant creeLe) { this.creeLe = creeLe; }

    public Instant getPublieLe() { return publieLe; }
    public void setPublieLe(Instant publieLe) { this.publieLe = publieLe; }

    public int getTentatives() { return tentatives; }
    public void setTentatives(int tentatives) { this.tentatives = tentatives; }
}
