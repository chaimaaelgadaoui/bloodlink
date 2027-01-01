package com.bloodlink.center.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "centre")
public class Centre {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Id du compte dans auth-service (en-tete X-User-Id) : proprietaire de la fiche. Sans cle etrangere. [SCRUM-66] */
    @Column(name = "utilisateur_id", unique = true)
    private Long utilisateurId;

    private String nom;
    private String adresse;
    private double latitude;
    private double longitude;
    private String telephone;

    /** [SCRUM-251] Ville du centre (liste de l'administrateur). Vide pour les fiches creees avant. */
    private String ville;

    /**
     * Faux quand l'administrateur a desactive le compte du centre (evenement centre-statut publie par auth-service).
     * Un centre desactive n'apparait plus dans les reserves publiques. Vrai par defaut, y compris pour les fiches existantes.
     */
    @Column(name = "actif", nullable = false, columnDefinition = "boolean not null default true")
    private boolean actif = true;

    /** Date du dernier evenement centre-statut applique : un evenement plus ancien recu en retard est ignore. */
    @Column(name = "statut_modifie_le")
    private Instant statutModifieLe;

    public Centre() {
    }

    public boolean isActif() {
        return actif;
    }

    public void setActif(boolean actif) {
        this.actif = actif;
    }

    public Instant getStatutModifieLe() {
        return statutModifieLe;
    }

    public void setStatutModifieLe(Instant statutModifieLe) {
        this.statutModifieLe = statutModifieLe;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUtilisateurId() {
        return utilisateurId;
    }

    public void setUtilisateurId(Long utilisateurId) {
        this.utilisateurId = utilisateurId;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getAdresse() {
        return adresse;
    }

    public void setAdresse(String adresse) {
        this.adresse = adresse;
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public String getTelephone() {
        return telephone;
    }

    public void setTelephone(String telephone) {
        this.telephone = telephone;
    }
    public String getVille() {
        return ville;
    }

    public void setVille(String ville) {
        this.ville = ville;
    }
}
