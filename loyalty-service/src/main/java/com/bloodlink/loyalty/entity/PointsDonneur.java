package com.bloodlink.loyalty.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

    private int pointsActuels;

    private String niveau;

    private int nombreDonsTotal;

    public PointsDonneur() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getDonneurId() { return donneurId; }
    public void setDonneurId(Long donneurId) { this.donneurId = donneurId; }

    public int getPointsActuels() { return pointsActuels; }
    public void setPointsActuels(int pointsActuels) { this.pointsActuels = pointsActuels; }

    public String getNiveau() { return niveau; }
    public void setNiveau(String niveau) { this.niveau = niveau; }

    public int getNombreDonsTotal() { return nombreDonsTotal; }
    public void setNombreDonsTotal(int nombreDonsTotal) { this.nombreDonsTotal = nombreDonsTotal; }
}
