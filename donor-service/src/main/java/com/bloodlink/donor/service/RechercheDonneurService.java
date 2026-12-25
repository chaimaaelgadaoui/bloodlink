package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.DonneurRechercheResponse;
import com.bloodlink.donor.repository.DonneurRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Recherche des donneurs par groupes sanguins, pour le matching-service [SCRUM-244]. */
@Service
public class RechercheDonneurService {

    /** Nom long (envoye par le matching-service) -> symbole (saisi dans le profil). */
    private static final Map<String, String> GROUPES = new LinkedHashMap<>();

    static {
        GROUPES.put("O_NEGATIF", "O-");
        GROUPES.put("O_POSITIF", "O+");
        GROUPES.put("A_NEGATIF", "A-");
        GROUPES.put("A_POSITIF", "A+");
        GROUPES.put("B_NEGATIF", "B-");
        GROUPES.put("B_POSITIF", "B+");
        GROUPES.put("AB_NEGATIF", "AB-");
        GROUPES.put("AB_POSITIF", "AB+");
    }

    private final DonneurRepository donneurRepository;

    public RechercheDonneurService(DonneurRepository donneurRepository) {
        this.donneurRepository = donneurRepository;
    }

    /** Accepte O- ou O_NEGATIF (majuscules ou minuscules). Un groupe inconnu ou une liste vide -> 400. */
    @Transactional(readOnly = true)
    @com.bloodlink.donor.audit.AuditAcces(action = "DONNEURS_RECHERCHES", type = "MATCHING",
            cible = com.bloodlink.donor.audit.AuditAcces.Cible.DONNEURS_DU_RESULTAT)
    public List<DonneurRechercheResponse> rechercherParGroupes(List<String> groupes) {
        Set<String> nomsLongs = new LinkedHashSet<>();
        if (groupes != null) {
            for (String groupe : groupes) {
                nomsLongs.add(nomLong(groupe));
            }
        }
        if (nomsLongs.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Indiquez au moins un groupe sanguin (ex. groupes=O-,O+ ou groupes=O_NEGATIF)");
        }
        // On cherche les DEUX ecritures (O- et O_NEGATIF) : le resultat ne depend pas du format stocke.
        List<String> ecritures = new ArrayList<>();
        for (String nomLong : nomsLongs) {
            ecritures.add(GROUPES.get(nomLong));
            ecritures.add(nomLong);
        }
        return donneurRepository.findByGroupeSanguinIn(ecritures).stream()
                .filter(donneur -> donneur.getUtilisateurId() != null)
                .map(DonneurRechercheResponse::depuis)
                .toList();
    }

    /** "O-", "o_negatif", "O " (le "+" non encode d'une URL devient un espace) -> "O_NEGATIF" / "O_POSITIF". */
    static String nomLong(String valeur) {
        if (valeur == null || valeur.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Groupe sanguin vide");
        }
        String brut = valeur.toUpperCase(Locale.ROOT);
        String v = brut.strip();
        if (brut.endsWith(" ") && GROUPES.containsValue(v + "+")) {
            v = v + "+";
        }
        if (GROUPES.containsKey(v)) {
            return v;
        }
        for (Map.Entry<String, String> groupe : GROUPES.entrySet()) {
            if (groupe.getValue().equals(v)) {
                return groupe.getKey();
            }
        }
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Groupe sanguin inconnu : " + valeur.strip() + " (attendu : O-, O+, A-, A+, B-, B+, AB-, AB+ ou O_NEGATIF...)");
    }
}