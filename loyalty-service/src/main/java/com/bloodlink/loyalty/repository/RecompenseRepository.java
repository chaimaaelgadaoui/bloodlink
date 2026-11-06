package com.bloodlink.loyalty.repository;

import com.bloodlink.loyalty.entity.Recompense;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RecompenseRepository extends JpaRepository<Recompense, Long> {

    List<Recompense> findByPartenaireId(Long partenaireId);
}
