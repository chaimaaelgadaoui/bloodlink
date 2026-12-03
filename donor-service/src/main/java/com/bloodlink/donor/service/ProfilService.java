package com.bloodlink.donor.service;

import com.bloodlink.donor.audit.AuditAcces;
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

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Profil du donneur connecte [SCRUM-62] + eligibilite [SCRUM-72].
 * L'identite vient TOUJOURS des en-tetes poses par la gateway (X-User-Id, X-User-Role),
 * jamais du body ni de l'URL : un donneur ne peut acceder qu'a SON profil.
 */
@Service
public class ProfilService {

    public static final String ROLE_DONNEUR = "DONNEUR";

    private final DonneurRepository donneurRepository;
    private final EligibiliteCalculateur eligibiliteCalculateur;

    public ProfilService(DonneurRepository donneurRepository,
                         EligibiliteCalculateur eligibiliteCalculateur) {
        this.donneurRepository = donneurRepository;
        this.eligibiliteCalculateur = eligibiliteCalculateur;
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

    /** Id du profil donneur d'un compte, SANS tracer d'acces : sert seulement a retrouver l'id [SCRUM-109]. */
    @Transactional(readOnly = true)
    public Long identifierProfil(Long utilisateurId) {
        return trouver(utilisateurId).getId();
    }

    /** GET /api/donors/me : le profil du compte connecte. Acces trace [SCRUM-109]. */
    @AuditAcces(action = "PROFIL_CONSULTE", type = "PROFIL", cible = AuditAcces.Cible.COMPTE_EN_ARGUMENT)
    @Transactional(readOnly = true)
    public ProfilResponse consulter(Long utilisateurId) {
        return ProfilResponse.from(trouver(utilisateurId));
    }

    /** GET /api/donors/me/eligibility : eligibilite calculee a la date du jour [SCRUM-72]. */
    @AuditAcces(action = "ELIGIBILITE_CONSULTEE", type = "PROFIL", cible = AuditAcces.Cible.COMPTE_EN_ARGUMENT)
    @Transactional(readOnly = true)
    public EligibiliteCalculateur.Resultat consulterEligibilite(Long utilisateurId) {
        return eligibiliteCalculateur.calculer(trouver(utilisateurId), LocalDate.now());
    }

    /** PUT /api/donors/me : cree le profil s'il n'existe pas, sinon le modifie. */
    @AuditAcces(action = "PROFIL_MODIFIE", type = "PROFIL", cible = AuditAcces.Cible.COMPTE_EN_ARGUMENT)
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

        // Seuls les champs du profil sont modifiables par le donneur.
        donneur.setNom(request.nom().trim());
        donneur.setEmail(email);
        donneur.setTelephone(request.telephone().trim());
        donneur.setGroupeSanguin(request.groupeSanguin());
        donneur.setDateNaissance(request.dateNaissance());
        donneur.setPoids(request.poids());
        donneur.setLatitude(request.latitude());
        donneur.setLongitude(request.longitude());

        // statutEligibilite est calcule par le systeme, jamais envoye par le donneur [SCRUM-72]
        mettreAJourStatut(donneur, LocalDate.now());

        Donneur sauvegarde = donneurRepository.save(donneur);
        return new Resultat(ProfilResponse.from(sauvegarde), cree);
    }

    /**
     * Recalcule le statut de TOUS les donneurs (l'eligibilite change avec le temps).
     * Renvoie le nombre de donneurs dont le statut a change [SCRUM-72].
     */
    @Transactional
    public int recalculerTous(LocalDate aujourdhui) {
        List<Donneur> donneurs = donneurRepository.findAll();
        int changes = 0;
        for (Donneur donneur : donneurs) {
            if (mettreAJourStatut(donneur, aujourdhui)) {
                changes++;
            }
        }
        return changes;
    }

    /** Calcule et stocke le statut. Renvoie vrai si la valeur a change. */
    private boolean mettreAJourStatut(Donneur donneur, LocalDate aujourdhui) {
        String nouveau = eligibiliteCalculateur.calculer(donneur, aujourdhui).statut();
        boolean change = !nouveau.equals(donneur.getStatutEligibilite());
        donneur.setStatutEligibilite(nouveau);
        return change;
    }

    private Donneur trouver(Long utilisateurId) {
        return donneurRepository.findByUtilisateurId(utilisateurId)
                .orElseThrow(ProfilIntrouvableException::new);
    }
}