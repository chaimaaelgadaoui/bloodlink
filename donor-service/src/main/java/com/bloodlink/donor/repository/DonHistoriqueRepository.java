package com.bloodlink.donor.repository;

import com.bloodlink.donor.entity.DonHistorique;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/** Acces a l'historique des dons [SCRUM-73]. */
public interface DonHistoriqueRepository extends JpaRepository<DonHistorique, Long> {

    /** Anti-doublon : ce don a-t-il deja ete enregistre ? */
    boolean existsByDonId(Long donId);

    /** Les dons d'un donneur, du plus recent au plus ancien. */
    List<DonHistorique> findByDonneurIdOrderByDateDonDesc(Long donneurId);
}