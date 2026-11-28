package com.bloodlink.center.repository;

import java.util.List;
import java.util.Optional;

import com.bloodlink.center.entity.Centre;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CentreRepository extends JpaRepository<Centre, Long> {

    /** La fiche du compte connecte (en-tete X-User-Id) [SCRUM-66]. */
    Optional<Centre> findByUtilisateurId(Long utilisateurId);

    /** [SCRUM-251] Fiches de plusieurs comptes (liste des centres de l'administrateur). */
    List<Centre> findByUtilisateurIdIn(List<Long> utilisateurIds);
}
