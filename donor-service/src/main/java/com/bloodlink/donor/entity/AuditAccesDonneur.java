package com.bloodlink.donor.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Journal d'audit [SCRUM-109] : une ligne = un acces aux donnees d'UN donneur (qui, quoi, quand).
 * Ne contient JAMAIS de donnee du donneur (nom, email, telephone, groupe sanguin, position) :
 * uniquement des identifiants, pour ne pas contourner le chiffrement des donnees [SCRUM-102].
 */
@Entity
@Table(name = "audit_acces_donneur", indexes = {
        @Index(name = "idx_audit_donneur", columnList = "donneurId"),
        @Index(name = "idx_audit_date", columnList = "dateAcces")
})
public class AuditAccesDonneur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Id du compte qui a consulte (X-User-Id). Vide pour un appel de service a service. */
    private Long acteurId;

    /** Role de l'acteur : DONNEUR, CENTRE, ADMIN... ou SERVICE (appel interne sans utilisateur). */
    @Column(nullable = false, length = 30)
    private String acteurRole;

    /** Ce qui a ete fait, ex. PROFIL_CONSULTE, DOCUMENT_TELECHARGE. */
    @Column(nullable = false, length = 50)
    private String action;

    /** Id du profil donneur (Donneur.id) dont les donnees ont ete lues. */
    @Column(nullable = false)
    private Long donneurId;

    @Column(nullable = false)
    private LocalDateTime dateAcces;

    public AuditAccesDonneur() {
    }

    public AuditAccesDonneur(Long acteurId, String acteurRole, String action, Long donneurId, LocalDateTime dateAcces) {
        this.acteurId = acteurId;
        this.acteurRole = acteurRole;
        this.action = action;
        this.donneurId = donneurId;
        this.dateAcces = dateAcces;
    }

    public Long getId() { return id; }
    public Long getActeurId() { return acteurId; }
    public String getActeurRole() { return acteurRole; }
    public String getAction() { return action; }
    public Long getDonneurId() { return donneurId; }
    public LocalDateTime getDateAcces() { return dateAcces; }
}
