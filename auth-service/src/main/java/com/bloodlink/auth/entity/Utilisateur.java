package com.bloodlink.auth.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "utilisateur")
public class Utilisateur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String nom;

    @Column(nullable = false, unique = true)
    private String email;

    // Mot de passe chiffre avec BCrypt (jamais en clair)
    @Column(nullable = false)
    private String motDePasse;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    private LocalDateTime dateCreation;

    // Email confirme par le lien recu ? (null = compte cree avant cette fonctionnalite -> considere verifie)
    private Boolean emailVerifie;

    /** [SCRUM-251] false = compte desactive par l'admin (connexion refusee, donnees conservees). null = actif (comptes existants). */
    private Boolean actif;

    // Double authentification par application (TOTP) : secret chiffre AES-GCM, jamais en clair
    @Column(length = 255)
    private String totpSecretChiffre;

    private Boolean totpActive;

    // Dernier creneau TOTP accepte : un meme code ne peut pas servir deux fois (anti-rejeu)
    private Long totpDernierCreneau;

    @PrePersist
    void avantEnregistrement() {
        this.dateCreation = LocalDateTime.now();
    }

    public Utilisateur() {
    }

    public Long getId() { return id; }
    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getMotDePasse() { return motDePasse; }
    public void setMotDePasse(String motDePasse) { this.motDePasse = motDePasse; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public LocalDateTime getDateCreation() { return dateCreation; }

    /** Les anciens comptes (valeur null) sont consideres comme verifies. */
    public boolean isEmailVerifie() { return !Boolean.FALSE.equals(emailVerifie); }
    public void setEmailVerifie(boolean emailVerifie) { this.emailVerifie = emailVerifie; }
    public boolean isActif() { return !Boolean.FALSE.equals(actif); }
    public void setActif(boolean actif) { this.actif = actif; }

    public String getTotpSecretChiffre() { return totpSecretChiffre; }
    public void setTotpSecretChiffre(String totpSecretChiffre) { this.totpSecretChiffre = totpSecretChiffre; }
    public boolean isTotpActive() { return Boolean.TRUE.equals(totpActive); }
    public void setTotpActive(boolean totpActive) { this.totpActive = totpActive; }
    public long getTotpDernierCreneau() { return totpDernierCreneau == null ? -1L : totpDernierCreneau; }
    public void setTotpDernierCreneau(long totpDernierCreneau) { this.totpDernierCreneau = totpDernierCreneau; }
}
