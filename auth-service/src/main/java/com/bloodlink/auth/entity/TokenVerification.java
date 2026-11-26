package com.bloodlink.auth.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Code de verification d'email (6 chiffres) envoye a un utilisateur [verification email].
 * On ne stocke que le HASH (SHA-256 de "id:code") : si la base fuit, les codes restent inconnus.
 */
@Entity
@Table(name = "token_verification")
public class TokenVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long utilisateurId;

    @Column(nullable = false, unique = true, length = 64)
    private String tokenHash;

    @Column(nullable = false)
    private LocalDateTime dateExpiration;

    @Column(nullable = false)
    private LocalDateTime dateCreation;

    // Nombre de codes faux deja tapes (anti-devinette)
    private Integer tentatives;

    @PrePersist
    void avantEnregistrement() {
        if (dateCreation == null) {
            dateCreation = LocalDateTime.now();
        }
        if (tentatives == null) {
            tentatives = 0;
        }
    }

    public boolean estExpire(LocalDateTime maintenant) {
        return dateExpiration.isBefore(maintenant);
    }

    public int getTentatives() { return tentatives == null ? 0 : tentatives; }
    public void ajouterTentative() { tentatives = getTentatives() + 1; }

    public Long getId() { return id; }
    public Long getUtilisateurId() { return utilisateurId; }
    public void setUtilisateurId(Long utilisateurId) { this.utilisateurId = utilisateurId; }
    public String getTokenHash() { return tokenHash; }
    public void setTokenHash(String tokenHash) { this.tokenHash = tokenHash; }
    public LocalDateTime getDateExpiration() { return dateExpiration; }
    public void setDateExpiration(LocalDateTime dateExpiration) { this.dateExpiration = dateExpiration; }
    public LocalDateTime getDateCreation() { return dateCreation; }
}