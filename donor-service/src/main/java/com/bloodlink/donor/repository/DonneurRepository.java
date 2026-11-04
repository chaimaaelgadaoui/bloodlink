package com.bloodlink.donor.repository;

import com.bloodlink.donor.entity.Donneur;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DonneurRepository extends JpaRepository<Donneur, Long> {
}