package com.bloodlink.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Code de secours a usage unique (si le telephone est perdu). Seule l'empreinte SHA-256 est stockee. */
@Entity
@Table(name = "code_secours")
public class CodeSecours {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long utilisateurId;

    @Column(nullable = false, length = 64)
    private String empreinte;

    @Column(nullable = false)
    private boolean utilise;

    protected CodeSecours() {
    }

    public CodeSecours(Long utilisateurId, String empreinte) {
        this.utilisateurId = utilisateurId;
        this.empreinte = empreinte;
    }

    public Long getUtilisateurId() { return utilisateurId; }
    public String getEmpreinte() { return empreinte; }
    public boolean isUtilise() { return utilise; }
    public void marquerUtilise() { this.utilise = true; }
}
