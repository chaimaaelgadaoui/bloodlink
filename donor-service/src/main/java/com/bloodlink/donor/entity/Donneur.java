package com.bloodlink.donor.entity;

import com.bloodlink.donor.chiffrement.ChaineChiffreeConverter;
import com.bloodlink.donor.chiffrement.DateChiffreeConverter;
import com.bloodlink.donor.chiffrement.NombreChiffreConverter;
import jakarta.persistence.*;
import java.time.LocalDate;

/**
 * Profil d'un donneur.
 * [SCRUM-102] Donnees personnelles et medicales chiffrees en base (AES-256-GCM) : nom, telephone,
 * date de naissance, poids, date du dernier don. Restent en clair (choix documente dans le README) :
 * groupe sanguin et position (recherches du matching), e-mail (verification des doublons),
 * statut d'eligibilite (simple etat).
 */
@Entity
@Table(name = "donneur")
public class Donneur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Id du compte dans auth-service (en-tete X-User-Id) : relie le profil a son proprietaire [SCRUM-62] */
    @Column(unique = true)
    private Long utilisateurId;

    @Convert(converter = ChaineChiffreeConverter.class)
    @Column(nullable = false, length = 2048)
    private String nom;

    @Column(nullable = false, unique = true)
    private String email;

    @Convert(converter = ChaineChiffreeConverter.class)
    @Column(length = 512)
    private String telephone;

    @Column(nullable = false)
    private String groupeSanguin;

    @Convert(converter = DateChiffreeConverter.class)
    @Column(length = 512)
    private LocalDate dateNaissance;

    @Convert(converter = NombreChiffreConverter.class)
    @Column(length = 512)
    private double poids;

    private double latitude;

    private double longitude;

    @Convert(converter = DateChiffreeConverter.class)
    @Column(length = 512)
    private LocalDate dateDernierDon;

    private String statutEligibilite;

    public Donneur() {
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getUtilisateurId() { return utilisateurId; }
    public void setUtilisateurId(Long utilisateurId) { this.utilisateurId = utilisateurId; }

    public String getNom() { return nom; }
    public void setNom(String nom) { this.nom = nom; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getTelephone() { return telephone; }
    public void setTelephone(String telephone) { this.telephone = telephone; }

    public String getGroupeSanguin() { return groupeSanguin; }
    public void setGroupeSanguin(String groupeSanguin) { this.groupeSanguin = groupeSanguin; }

    public LocalDate getDateNaissance() { return dateNaissance; }
    public void setDateNaissance(LocalDate dateNaissance) { this.dateNaissance = dateNaissance; }

    public double getPoids() { return poids; }
    public void setPoids(double poids) { this.poids = poids; }

    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }

    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }

    public LocalDate getDateDernierDon() { return dateDernierDon; }
    public void setDateDernierDon(LocalDate dateDernierDon) { this.dateDernierDon = dateDernierDon; }

    public String getStatutEligibilite() { return statutEligibilite; }
    public void setStatutEligibilite(String statutEligibilite) { this.statutEligibilite = statutEligibilite; }
}
