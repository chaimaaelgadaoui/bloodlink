package com.bloodlink.loyalty.repository;

import com.bloodlink.loyalty.entity.DonCredite;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DonCrediteRepository extends JpaRepository<DonCredite, Long> {

    boolean existsByDonId(Long donId);
}
