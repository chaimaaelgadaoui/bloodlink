package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.ProfilRequest;
import com.bloodlink.donor.dto.ProfilResponse;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.exception.AccesRefuseException;
import com.bloodlink.donor.exception.EmailDejaUtiliseException;
import com.bloodlink.donor.exception.NonAuthentifieException;
import com.bloodlink.donor.exception.ProfilIntrouvableException;
import com.bloodlink.donor.repository.DonneurRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Profil du donneur connecte [SCRUM-62].
 * L'identite vient TOUJOURS des en-tetes poses par la gateway (X-User-Id, X-User-Role),
 * jamais du body ni de l'URL : un donneur ne peut acceder qu'a SON profil.
 */
@Service
public class ProfilService {

    public static final String ROLE_DONNEUR = "DONNEUR";

    private final DonneurRepository donneurRepository;

    public ProfilService(DonneurRepository donneurRepository) {
        this.donneurRepository = donneurRepository;
    }

    /** Resultat d'un PUT : le profil + s'il vient d'etre cree (201) ou modifie (200). */
    public record Resultat(ProfilResponse profil, boolean cree) {
    }

    /** Verifie l'identite transmise par la gateway et renvoie l'id du compte. */
    public Long verifierDonneur(String userIdHeader, String roleHeader) {
        if (userIdHeader == null || userIdHeader.isBlank()) {
            throw new NonAuthentifieException();
        }
        Long utilisateurId;
        try {
            utilisateurId = Long.valueOf(userIdHeader.trim());
        } catch (NumberFormatException e) {
            throw new NonAuthentifieException();
        }
        if (!ROLE_DONNEUR.equals(roleHeader)) {
            throw new AccesRefuseException();
        }
        return utilisateurId;
    }

    /** GET /api/donors/me : le profil du compte connecte. */
    @Transactional(readOnly = true)
    public ProfilResponse consulter(Long utilisateurId) {
        Donneur donneur = donneurRepository.findByUtilisateurId(utilisateurId)
                .orElseThrow(ProfilIntrouvableException::new);
        return ProfilResponse.from(donneur);
    }

    /** PUT /api/donors/me : cree le profil s'il n'existe pas, sinon le modifie. */
    @Transactional
    public Resultat enregistrer(Long utilisateurId, ProfilRequest request) {
        String email = request.email().trim().toLowerCase();
        Optional<Donneur> existant = donneurRepository.findByUtilisateurId(utilisateurId);

        Donneur donneur;
        boolean cree;
        if (existant.isPresent()) {
            donneur = existant.get();
            if (donneurRepository.existsByEmailAndIdNot(email, donneur.getId())) {
                throw new EmailDejaUtiliseException(email);
            }
            cree = false;
        } else {
            if (donneurRepository.existsByEmail(email)) {
                throw new EmailDejaUtiliseException(email);
            }
            donneur = new Donneur();
            donneur.setUtilisateurId(utilisateurId);
            cree = true;
        }

        // Seuls les champs du profil sont modifiables :
        // dateDernierDon et statutEligibilite restent geres par le systeme.
        donneur.setNom(request.nom().trim());
        donneur.setEmail(email);
        donneur.setTelephone(request.telephone().trim());
        donneur.setGroupeSanguin(request.groupeSanguin());
        donneur.setDateNaissance(request.dateNaissance());
        donneur.setPoids(request.poids());
        donneur.setLatitude(request.latitude());
        donneur.setLongitude(request.longitude());

        Donneur sauvegarde = donneurRepository.save(donneur);
        return new Resultat(ProfilResponse.from(sauvegarde), cree);
    }
}