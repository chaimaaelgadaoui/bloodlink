package com.bloodlink.request.repository;

import com.bloodlink.request.entity.DemandeDon;
import com.bloodlink.request.enums.StatutDemande;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DemandeDonRepository extends JpaRepository<DemandeDon, Long> {
    List<DemandeDon> findByStatut(StatutDemande statut);
    List<DemandeDon> findByCentreIdOrderByDateCreationDesc(Long centreId);
}