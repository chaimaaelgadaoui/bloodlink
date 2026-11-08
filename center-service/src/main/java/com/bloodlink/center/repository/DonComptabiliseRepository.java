package com.bloodlink.center.repository;

import com.bloodlink.center.entity.DonComptabilise;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DonComptabiliseRepository extends JpaRepository<DonComptabilise, Long> {

    boolean existsByDonId(Long donId);
}
