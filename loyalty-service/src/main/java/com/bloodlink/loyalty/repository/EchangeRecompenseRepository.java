package com.bloodlink.loyalty.repository;

import com.bloodlink.loyalty.entity.EchangeRecompense;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface EchangeRecompenseRepository extends JpaRepository<EchangeRecompense, Long> {

    List<EchangeRecompense> findByDonneurId(Long donneurId);
}
