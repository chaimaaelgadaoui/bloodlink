package com.bloodlink.request.repository;

import com.bloodlink.request.entity.Don;
import com.bloodlink.request.enums.StatutDon;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DonRepository extends JpaRepository<Don, Long> {
    List<Don> findByDemandeId(Long demandeId);
    List<Don> findByDemandeIdAndStatut(Long demandeId, StatutDon statut);
    List<Don> findByDonneurIdAndStatut(Long donneurId, StatutDon statut);
}