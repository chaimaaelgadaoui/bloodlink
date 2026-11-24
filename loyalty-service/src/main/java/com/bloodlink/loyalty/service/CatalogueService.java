package com.bloodlink.loyalty.service;

import java.util.Comparator;
import java.util.List;

import com.bloodlink.loyalty.dto.PartenaireRequest;
import com.bloodlink.loyalty.dto.PartenaireResponse;
import com.bloodlink.loyalty.dto.RecompenseModification;
import com.bloodlink.loyalty.dto.RecompenseRequest;
import com.bloodlink.loyalty.dto.RecompenseResponse;
import com.bloodlink.loyalty.entity.Partenaire;
import com.bloodlink.loyalty.entity.Recompense;
import com.bloodlink.loyalty.exception.ApiException;
import com.bloodlink.loyalty.repository.PartenaireRepository;
import com.bloodlink.loyalty.repository.RecompenseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Catalogue des recompenses et partenaires [SCRUM-82] : lecture pour tous, gestion reservee a l'ADMIN (pas de suppression). */
@Service
public class CatalogueService {

    private final PartenaireRepository partenaireRepository;
    private final RecompenseRepository recompenseRepository;

    public CatalogueService(PartenaireRepository partenaireRepository, RecompenseRepository recompenseRepository) {
        this.partenaireRepository = partenaireRepository;
        this.recompenseRepository = recompenseRepository;
    }

    @Transactional(readOnly = true)
    public List<RecompenseResponse> recompenses(boolean disponiblesSeulement) {
        List<Recompense> liste = disponiblesSeulement ? recompenseRepository.catalogueDisponible()
                : recompenseRepository.catalogue();
        return liste.stream().map(RecompenseResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public RecompenseResponse recompense(Long id) {
        return recompenseRepository.trouverAvecPartenaire(id).map(RecompenseResponse::from)
                .orElseThrow(() -> recompenseInconnue(id));
    }

    @Transactional(readOnly = true)
    public List<PartenaireResponse> partenaires() {
        return partenaireRepository.findAll().stream()
                .sorted(Comparator.comparing(Partenaire::getNom, String.CASE_INSENSITIVE_ORDER))
                .map(PartenaireResponse::from).toList();
    }

    @Transactional
    public PartenaireResponse creerPartenaire(PartenaireRequest request) {
        Partenaire p = new Partenaire();
        p.setNom(request.nom().trim());
        p.setType(request.type());
        p.setAdresse(request.adresse());
        return PartenaireResponse.from(partenaireRepository.saveAndFlush(p));
    }

    @Transactional
    public RecompenseResponse creerRecompense(RecompenseRequest request) {
        Partenaire partenaire = partenaireRepository.findById(request.partenaireId())
                .orElseThrow(() -> ApiException.introuvable("PARTENAIRE_INCONNU",
                        "Partenaire introuvable : " + request.partenaireId()));
        Recompense r = new Recompense();
        r.setNom(request.nom().trim());
        r.setDescription(request.description());
        r.setType(request.type());
        r.setCoutPoints(request.coutPoints());
        r.setStockDisponible(request.stockDisponible());
        r.setPartenaire(partenaire);
        return RecompenseResponse.from(recompenseRepository.saveAndFlush(r));
    }

    /** Remplace nom, description, type, cout et stock (le partenaire ne change pas). */
    @Transactional
    public RecompenseResponse modifierRecompense(Long id, RecompenseModification modif) {
        Recompense r = recompenseRepository.trouverPourMiseAJour(id).orElseThrow(() -> recompenseInconnue(id));
        r.setNom(modif.nom().trim());
        r.setDescription(modif.description());
        r.setType(modif.type());
        r.setCoutPoints(modif.coutPoints());
        r.setStockDisponible(modif.stockDisponible());
        return RecompenseResponse.from(recompenseRepository.saveAndFlush(r));
    }

    private static ApiException recompenseInconnue(Long id) {
        return ApiException.introuvable("RECOMPENSE_INCONNUE", "Recompense introuvable : " + id);
    }
}
