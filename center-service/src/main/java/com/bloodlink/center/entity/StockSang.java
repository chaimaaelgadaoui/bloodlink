package com.bloodlink.center.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "stock_sang",
        uniqueConstraints = @UniqueConstraint(name = "uk_stock_centre_groupe", columnNames = {"centre_id", "groupe_sanguin"}))
public class StockSang {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "centre_id", nullable = false)
    private Centre centre;

    /** Un seul stock par (centre, groupe sanguin) [SCRUM-67]. */
    @Enumerated(EnumType.STRING)
    @Column(name = "groupe_sanguin", nullable = false)
    private GroupeSanguin groupeSanguin;
    private int quantitePoches;
    private int seuilAlerte;
    /** Nom de colonne fixe (= celui deja genere par la strategie de nommage) : utilise par la requete native de SCRUM-80. */
    @Column(name = "datemaj")
    private Instant dateMAJ;

    public StockSang() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Centre getCentre() {
        return centre;
    }

    public void setCentre(Centre centre) {
        this.centre = centre;
    }

    public GroupeSanguin getGroupeSanguin() {
        return groupeSanguin;
    }

    public void setGroupeSanguin(GroupeSanguin groupeSanguin) {
        this.groupeSanguin = groupeSanguin;
    }

    public int getQuantitePoches() {
        return quantitePoches;
    }

    public void setQuantitePoches(int quantitePoches) {
        this.quantitePoches = quantitePoches;
    }

    public int getSeuilAlerte() {
        return seuilAlerte;
    }

    public void setSeuilAlerte(int seuilAlerte) {
        this.seuilAlerte = seuilAlerte;
    }

    public Instant getDateMAJ() {
        return dateMAJ;
    }

    public void setDateMAJ(Instant dateMAJ) {
        this.dateMAJ = dateMAJ;
    }
}
