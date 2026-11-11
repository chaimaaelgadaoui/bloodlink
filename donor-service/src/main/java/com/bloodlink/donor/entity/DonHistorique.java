package com.bloodlink.donor.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** Historique des dons valides d'un donneur [SCRUM-73]. Une ligne = un don valide. */
@Entity
@Table(name = "don_historique")
public class DonHistorique {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Id du don dans request-service. Unique : un meme don n'est jamais compte deux fois. */
    @Column(nullable = false, unique = true)
    private Long donId;

    /** Id du profil donneur (Donneur.id). */
    @Column(nullable = false)
    private Long donneurId;

    private Long demandeId;

    private Long centreId;

    private String groupeSanguin;

    private Integer quantite;

    @Column(nullable = false)
    private LocalDateTime dateDon;

    private LocalDateTime dateEnregistrement;

    @PrePersist
    void avantEnregistrement() {
        this.dateEnregistrement = LocalDateTime.now();
    }

    public DonHistorique() {
    }

    public Long getId() { return id; }

    public Long getDonId() { return donId; }
    public void setDonId(Long donId) { this.donId = donId; }

    public Long getDonneurId() { return donneurId; }
    public void setDonneurId(Long donneurId) { this.donneurId = donneurId; }

    public Long getDemandeId() { return demandeId; }
    public void setDemandeId(Long demandeId) { this.demandeId = demandeId; }

    public Long getCentreId() { return centreId; }
    public void setCentreId(Long centreId) { this.centreId = centreId; }

    public String getGroupeSanguin() { return groupeSanguin; }
    public void setGroupeSanguin(String groupeSanguin) { this.groupeSanguin = groupeSanguin; }

    public Integer getQuantite() { return quantite; }
    public void setQuantite(Integer quantite) { this.quantite = quantite; }

    public LocalDateTime getDateDon() { return dateDon; }
    public void setDateDon(LocalDateTime dateDon) { this.dateDon = dateDon; }

    public LocalDateTime getDateEnregistrement() { return dateEnregistrement; }
}