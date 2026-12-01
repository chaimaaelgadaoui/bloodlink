package com.bloodlink.center.service;

import com.bloodlink.center.dto.CentreInterneRequest;
import com.bloodlink.center.dto.CentreInterneResponse;
import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.exception.ApiException;
import com.bloodlink.center.repository.CentreRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fiches des centres gerees pour l'administrateur (appele uniquement par l'auth-service) [SCRUM-251]. */
@Service
public class CentreInterneService {

    private final CentreRepository centreRepository;

    public CentreInterneService(CentreRepository centreRepository) {
        this.centreRepository = centreRepository;
    }

    /** Cree la fiche d'un nouveau compte CENTRE. Une seule fiche par compte. */
    @Transactional
    public CentreInterneResponse creer(CentreInterneRequest request) {
        if (centreRepository.findByUtilisateurId(request.utilisateurId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "Une fiche centre existe deja pour ce compte");
        }
        Centre centre = new Centre();
        centre.setUtilisateurId(request.utilisateurId());
        centre.setNom(request.nom().trim());
        centre.setAdresse(request.adresse().trim());
        centre.setVille(request.ville().trim());
        centre.setLatitude(request.latitude());
        centre.setLongitude(request.longitude());
        centre.setTelephone(request.telephone());
        return CentreInterneResponse.depuis(centreRepository.saveAndFlush(centre));
    }

    /** Fiches de plusieurs comptes (liste des centres de l'administrateur). */
    @Transactional(readOnly = true)
    public List<CentreInterneResponse> lister(List<Long> utilisateurIds) {
        if (utilisateurIds == null || utilisateurIds.isEmpty()) {
            return List.of();
        }
        return centreRepository.findByUtilisateurIdIn(utilisateurIds).stream()
                .map(CentreInterneResponse::depuis)
                .toList();
    }
}
