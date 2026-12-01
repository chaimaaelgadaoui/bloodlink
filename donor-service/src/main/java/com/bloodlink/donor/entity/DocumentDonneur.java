package com.bloodlink.donor.entity;

import com.bloodlink.donor.chiffrement.ChaineChiffreeConverter;
import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Fiche d'un document depose par un donneur [SCRUM-74].
 * Le fichier est sur le disque sous un nom UUID (nomStockage),
 * jamais sous le nom envoye par l'utilisateur.
 * [SCRUM-102] Le nom d'origine (ex. "analyse_sang.pdf") est chiffre en base, et le contenu du fichier
 * est chiffre sur le disque (DocumentService).
 */
@Entity
@Table(name = "document_donneur")
public class DocumentDonneur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long donneurId;

    @Convert(converter = ChaineChiffreeConverter.class)
    @Column(nullable = false, length = 2048)
    private String nomOriginal;

    @Column(nullable = false, length = 100)
    private String typeMime;

    @Column(nullable = false)
    private Long taille;

    @Column(nullable = false, unique = true, length = 64)
    private String nomStockage;

    @Column(nullable = false)
    private LocalDateTime dateDepot;

    @PrePersist
    void avantEnregistrement() {
        if (dateDepot == null) {
            dateDepot = LocalDateTime.now();
        }
    }

    public Long getId() { return id; }
    public Long getDonneurId() { return donneurId; }
    public void setDonneurId(Long donneurId) { this.donneurId = donneurId; }
    public String getNomOriginal() { return nomOriginal; }
    public void setNomOriginal(String nomOriginal) { this.nomOriginal = nomOriginal; }
    public String getTypeMime() { return typeMime; }
    public void setTypeMime(String typeMime) { this.typeMime = typeMime; }
    public Long getTaille() { return taille; }
    public void setTaille(Long taille) { this.taille = taille; }
    public String getNomStockage() { return nomStockage; }
    public void setNomStockage(String nomStockage) { this.nomStockage = nomStockage; }
    public LocalDateTime getDateDepot() { return dateDepot; }
}
