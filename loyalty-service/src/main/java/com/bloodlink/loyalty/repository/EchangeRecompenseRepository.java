package com.bloodlink.loyalty.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.bloodlink.loyalty.entity.EchangeRecompense;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface EchangeRecompenseRepository extends JpaRepository<EchangeRecompense, Long> {

    List<EchangeRecompense> findByDonneurId(Long donneurId);

    @Query("select e from EchangeRecompense e join fetch e.recompense r join fetch r.partenaire "
            + "where e.donneurId = :donneurId order by e.dateEchange desc, e.id desc")
    List<EchangeRecompense> historique(@Param("donneurId") Long donneurId);

    @Query("select e from EchangeRecompense e join fetch e.recompense r join fetch r.partenaire "
            + "where e.codeUtilisation = :code")
    Optional<EchangeRecompense> trouverParCode(@Param("code") String code);

    boolean existsByCodeUtilisation(String codeUtilisation);

    /**
     * Marque le code comme utilise SEULEMENT s'il est encore GENERE, en une instruction atomique [SCRUM-82] :
     * deux utilisations simultanees du meme code ne peuvent pas reussir toutes les deux.
     * @return 1 si le code vient d'etre utilise, 0 s'il est inconnu ou deja utilise
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update EchangeRecompense e set e.statut = com.bloodlink.loyalty.entity.StatutEchange.UTILISE, "
            + "e.dateUtilisation = :maintenant "
            + "where e.codeUtilisation = :code and e.statut = com.bloodlink.loyalty.entity.StatutEchange.GENERE")
    int marquerUtilise(@Param("code") String code, @Param("maintenant") LocalDateTime maintenant);
}
