package com.bloodlink.loyalty.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/**
 * Échange d'une {@link Recompense} par un donneur.
 * {@code donneurId} référence le donor-service (simple identifiant, sans clé étrangère) ;
 * {@code recompense} est une vraie clé étrangère car elle est dans la même base.
 */
@Entity
@Table(name = "echange_recompense")
public class EchangeRecompense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long donneurId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recompense_id", nullable = false)
    private Recompense recompense;

    private LocalDateTime dateEchange;

    private String statut;

    private String codeUtilisation;

    public EchangeRecompense() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getDonneurId() { return donneurId; }
    public void setDonneurId(Long donneurId) { this.donneurId = donneurId; }

    public Recompense getRecompense() { return recompense; }
    public void setRecompense(Recompense recompense) { this.recompense = recompense; }

    public LocalDateTime getDateEchange() { return dateEchange; }
    public void setDateEchange(LocalDateTime dateEchange) { this.dateEchange = dateEchange; }

    public String getStatut() { return statut; }
    public void setStatut(String statut) { this.statut = statut; }

    public String getCodeUtilisation() { return codeUtilisation; }
    public void setCodeUtilisation(String codeUtilisation) { this.codeUtilisation = codeUtilisation; }
}
