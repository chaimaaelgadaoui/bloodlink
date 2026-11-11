package com.bloodlink.loyalty.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Solde de points de fidélité d'un donneur.
 * {@code donneurId} référence le donneur du donor-service : simple identifiant, sans clé étrangère
 * (chaque microservice a sa propre base). Un seul enregistrement par donneur (contrainte d'unicité).
 */
@Entity
@Table(name = "points_donneur")
public class PointsDonneur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private Long donneurId;

    /** Solde de points depensable : SCRUM-82 le diminuera lors d'un echange de recompense. */
    private int pointsActuels;

    /** Total des points GAGNES, jamais diminue : sert a calculer le niveau, qui ne baisse donc pas apres un echange [SCRUM-81]. */
    @Column(name = "points_cumules", nullable = false, columnDefinition = "integer not null default 0")
    private int pointsCumules;

    @Enumerated(EnumType.STRING)
    private NiveauFidelite niveau;

    private int nombreDonsTotal;

    public PointsDonneur() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getDonneurId() { return donneurId; }
    public void setDonneurId(Long donneurId) { this.donneurId = donneurId; }

    public int getPointsActuels() { return pointsActuels; }
    public void setPointsActuels(int pointsActuels) { this.pointsActuels = pointsActuels; }

    public int getPointsCumules() { return pointsCumules; }
    public void setPointsCumules(int pointsCumules) { this.pointsCumules = pointsCumules; }

    public NiveauFidelite getNiveau() { return niveau; }
    public void setNiveau(NiveauFidelite niveau) { this.niveau = niveau; }

    public int getNombreDonsTotal() { return nombreDonsTotal; }
    public void setNombreDonsTotal(int nombreDonsTotal) { this.nombreDonsTotal = nombreDonsTotal; }
}
