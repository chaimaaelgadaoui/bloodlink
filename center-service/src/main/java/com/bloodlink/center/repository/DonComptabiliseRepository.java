package com.bloodlink.center.repository;

import com.bloodlink.center.entity.DonComptabilise;
import java.time.Instant;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DonComptabiliseRepository extends JpaRepository<DonComptabilise, Long> {

    boolean existsByDonId(Long donId);

    List<DonComptabilise> findByCentreIdAndDateTraitementGreaterThanEqual(Long centreId, Instant depuis);
}
