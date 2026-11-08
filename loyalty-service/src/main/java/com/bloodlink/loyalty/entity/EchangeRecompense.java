package com.bloodlink.loyalty.entity;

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

import java.time.LocalDateTime;

/**
 * Échange d'une {@link Recompense} par un donneur.
 * {@code donneurId} référence le donor-service (simple identifiant, sans clé étrangère) ;
 * {@code recompense} est une vraie clé étrangère car elle est dans la même base.
 */
@Entity
@Table(name = "echange_recompense",
        uniqueConstraints = @UniqueConstraint(name = "uk_echange_code_utilisation", columnNames = "code_utilisation"))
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

    /** GENERE a la creation, UTILISE une seule fois (SCRUM-82). */
    @Enumerated(EnumType.STRING)
    private StatutEchange statut;

    /** Code a usage unique remis au donneur (format BL-XXXX-XXXX-XXXX), unique en base [SCRUM-82]. */
    @Column(name = "code_utilisation", nullable = false)
    private String codeUtilisation;

    @Column(name = "date_utilisation")
    private LocalDateTime dateUtilisation;

    /** Cout en points au moment de l'echange (le cout du catalogue peut changer ensuite) [SCRUM-82]. */
    @Column(name = "points_depenses", nullable = false, columnDefinition = "integer not null default 0")
    private int pointsDepenses;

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

    public StatutEchange getStatut() { return statut; }
    public void setStatut(StatutEchange statut) { this.statut = statut; }

    public String getCodeUtilisation() { return codeUtilisation; }
    public void setCodeUtilisation(String codeUtilisation) { this.codeUtilisation = codeUtilisation; }

    public LocalDateTime getDateUtilisation() { return dateUtilisation; }
    public void setDateUtilisation(LocalDateTime dateUtilisation) { this.dateUtilisation = dateUtilisation; }

    public int getPointsDepenses() { return pointsDepenses; }
    public void setPointsDepenses(int pointsDepenses) { this.pointsDepenses = pointsDepenses; }
}
