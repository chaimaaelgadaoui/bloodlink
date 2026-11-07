package com.bloodlink.center.service;

import java.util.List;

import com.bloodlink.center.dto.CentreRequest;
import com.bloodlink.center.dto.CentreResponse;
import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.exception.ApiException;
import com.bloodlink.center.repository.CentreRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Fiche du centre [SCRUM-66].
 * L'identite vient TOUJOURS des en-tetes poses par l'api-gateway (X-User-Id, X-User-Role),
 * jamais du body ni de l'URL : un centre ne peut acceder qu'a SA fiche.
 */
@Service
public class CentreService {

    public static final String ROLE_CENTRE = "CENTRE";

    private final CentreRepository centreRepository;

    public CentreService(CentreRepository centreRepository) {
        this.centreRepository = centreRepository;
    }

    /** Resultat d'un PUT : la fiche + si elle vient d'etre creee (201) ou modifiee (200). */
    public record Resultat(CentreResponse centre, boolean cree) {
    }

    /** Utilisateur authentifie (tout role) : renvoie l'id du compte, sinon 401. */
    public Long verifierAuthentifie(String userIdHeader) {
        if (userIdHeader == null || userIdHeader.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Utilisateur non authentifie");
        }
        try {
            return Long.valueOf(userIdHeader.trim());
        } catch (NumberFormatException e) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Utilisateur non authentifie");
        }
    }

    /** Utilisateur authentifie avec le role CENTRE : renvoie l'id du compte, sinon 401 / 403. */
    public Long verifierCentre(String userIdHeader, String roleHeader) {
        Long utilisateurId = verifierAuthentifie(userIdHeader);
        if (!ROLE_CENTRE.equals(roleHeader)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Acces reserve aux comptes CENTRE");
        }
        return utilisateurId;
    }

    /** PUT /api/centers/me : cree la fiche du compte, ou la remplace si elle existe. */
    @Transactional
    public Resultat creerOuModifier(Long utilisateurId, CentreRequest request) {
        Centre centre = centreRepository.findByUtilisateurId(utilisateurId).orElse(null);
        boolean cree = centre == null;
        if (cree) {
            centre = new Centre();
            centre.setUtilisateurId(utilisateurId);
        }
        centre.setNom(request.nom().trim());
        centre.setAdresse(request.adresse().trim());
        centre.setLatitude(request.latitude());
        centre.setLongitude(request.longitude());
        centre.setTelephone(request.telephone());
        Centre enregistre = centreRepository.saveAndFlush(centre);
        return new Resultat(CentreResponse.from(enregistre), cree);
    }

    /** GET /api/centers/me. */
    @Transactional(readOnly = true)
    public CentreResponse maFiche(Long utilisateurId) {
        return centreRepository.findByUtilisateurId(utilisateurId)
                .map(CentreResponse::from)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Aucune fiche centre pour ce compte"));
    }

    /** GET /api/centers/{id}. */
    @Transactional(readOnly = true)
    public CentreResponse consulter(Long id) {
        return centreRepository.findById(id)
                .map(CentreResponse::from)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Centre introuvable : " + id));
    }

    /** GET /api/centers. */
    @Transactional(readOnly = true)
    public List<CentreResponse> lister() {
        return centreRepository.findAll().stream().map(CentreResponse::from).toList();
    }
}
