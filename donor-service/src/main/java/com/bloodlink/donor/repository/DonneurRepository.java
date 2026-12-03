package com.bloodlink.donor.repository;

import com.bloodlink.donor.entity.Donneur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DonneurRepository extends JpaRepository<Donneur, Long> {

    /** Le profil du compte connecte (en-tete X-User-Id) [SCRUM-62]. */
    Optional<Donneur> findByUtilisateurId(Long utilisateurId);

    /** Profils d'une liste de comptes (journal d'audit) [SCRUM-109]. */
    List<Donneur> findByUtilisateurIdIn(java.util.Collection<Long> utilisateurIds);

    /** Creation du profil : l'email est-il deja utilise ? */
    boolean existsByEmail(String email);

    /** Modification : l'email est-il utilise par UN AUTRE donneur ? */
    boolean existsByEmailAndIdNot(String email, Long id);

    /** Donneurs du carre (latitude/longitude) qui entoure un point : premier filtre avant le calcul de distance [SCRUM-248]. */
    List<Donneur> findByLatitudeBetweenAndLongitudeBetween(double latMin, double latMax, double lonMin, double lonMax);

    /** Donneurs dont le groupe sanguin est dans la liste (ex. O-, O_NEGATIF) : recherche du matching-service [SCRUM-244]. */
    List<Donneur> findByGroupeSanguinIn(List<String> groupes);
}
