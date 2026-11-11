package com.bloodlink.request.repository;

import com.bloodlink.request.entity.DonneurNotifie;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DonneurNotifieRepository extends JpaRepository<DonneurNotifie, Long> {
    boolean existsByDemandeIdAndDonneurId(Long demandeId, Long donneurId);
    List<DonneurNotifie> findByDemandeIdOrderByDistanceKmAsc(Long demandeId);
}