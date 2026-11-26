package com.bloodlink.request.repository;

import com.bloodlink.request.entity.ReponseDonneur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReponseDonneurRepository extends JpaRepository<ReponseDonneur, Long> {
    boolean existsByDemandeIdAndDonneurId(Long demandeId, Long donneurId);
    List<ReponseDonneur> findByDemandeIdOrderByDateReponseDesc(Long demandeId);
    List<ReponseDonneur> findByDonneurId(Long donneurId);
}