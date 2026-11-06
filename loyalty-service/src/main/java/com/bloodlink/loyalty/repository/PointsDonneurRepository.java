package com.bloodlink.loyalty.repository;

import com.bloodlink.loyalty.entity.PointsDonneur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PointsDonneurRepository extends JpaRepository<PointsDonneur, Long> {

    Optional<PointsDonneur> findByDonneurId(Long donneurId);
}
