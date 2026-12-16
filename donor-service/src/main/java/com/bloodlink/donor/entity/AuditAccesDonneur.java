package com.bloodlink.donor.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * Journal d'audit [SCRUM-109] : une ligne = un acces aux donnees d'UN donneur (qui, quoi, quand).
 * Ne contient JAMAIS de donnee du donneur (nom, email, telephone, groupe sanguin, position) :
 * uniquement des identifiants, pour ne pas contourner le chiffrement des donnees [SCRUM-102].
 */
@Entity
@Table(name = "journal_audit_donneur", indexes = {
        @Index(name = "idx_journal_donneur", columnList = "donneurId"),
        @Index(name = "idx_journal_date", columnList = "dateAcces")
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

    /** Type de donnee concernee : PROFIL, DOCUMENT, HISTORIQUE, MATCHING. */
    @Column(length = 20)
    private String typeDonnee;

    /** Id du profil donneur (Donneur.id) concerne. Vide pour un acces refuse sans donneur identifie. */
    private Long donneurId;

    /** Adresse IP du client (donnee personnelle). Vide tant que la gateway ne fournit pas un en-tete fiable. */
    @Column(length = 45)
    private String adresseIp;

    /** AUTORISE ou REFUSE. */
    @Column(nullable = false, length = 10)
    private String resultat;

    @Column(nullable = false)
    private LocalDateTime dateAcces;

    public AuditAccesDonneur() {
    }

    public AuditAccesDonneur(Long acteurId, String acteurRole, String action, String typeDonnee, Long donneurId,
                             String adresseIp, String resultat, LocalDateTime dateAcces) {
        this.acteurId = acteurId;
        this.acteurRole = acteurRole;
        this.action = action;
        this.typeDonnee = typeDonnee;
        this.donneurId = donneurId;
        this.adresseIp = adresseIp;
        this.resultat = resultat;
        this.dateAcces = dateAcces;
    }

    public Long getId() { return id; }
    public Long getActeurId() { return acteurId; }
    public String getActeurRole() { return acteurRole; }
    public String getAction() { return action; }
    public String getTypeDonnee() { return typeDonnee; }
    public Long getDonneurId() { return donneurId; }
    public String getAdresseIp() { return adresseIp; }
    public String getResultat() { return resultat; }
    public LocalDateTime getDateAcces() { return dateAcces; }
}
