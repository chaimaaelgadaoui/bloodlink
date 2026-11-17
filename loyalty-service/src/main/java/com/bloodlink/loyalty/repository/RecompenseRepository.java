package com.bloodlink.loyalty.repository;

import java.util.List;
import java.util.Optional;

import com.bloodlink.loyalty.entity.Recompense;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RecompenseRepository extends JpaRepository<Recompense, Long> {

    List<Recompense> findByPartenaireId(Long partenaireId);

    /** Catalogue trie par cout puis nom (partenaire charge en meme temps) [SCRUM-82]. */
    @Query("select r from Recompense r join fetch r.partenaire order by r.coutPoints, r.nom")
    List<Recompense> catalogue();

    @Query("select r from Recompense r join fetch r.partenaire where r.stockDisponible > 0 order by r.coutPoints, r.nom")
    List<Recompense> catalogueDisponible();

    @Query("select r from Recompense r join fetch r.partenaire where r.id = :id")
    Optional<Recompense> trouverAvecPartenaire(@Param("id") Long id);

    /**
     * Lecture avec verrou (SELECT ... FOR UPDATE) : le stock ne peut pas etre decremente deux fois en meme temps [SCRUM-82].
     * Volontairement SANS "join fetch" : avec une jointure le verrou n'etait pas pose (cinq echanges simultanes passaient
     * sur un stock de 1). Le partenaire (LAZY) se lit ensuite dans la meme transaction.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Recompense r where r.id = :id")
    Optional<Recompense> trouverPourMiseAJour(@Param("id") Long id);
}
