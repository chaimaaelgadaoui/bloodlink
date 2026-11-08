package com.bloodlink.loyalty.repository;

import java.util.List;

import com.bloodlink.loyalty.entity.EvenementSortant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvenementSortantRepository extends JpaRepository<EvenementSortant, Long> {

    /** Les evenements pas encore publies, du plus ancien au plus recent [SCRUM-83]. */
    List<EvenementSortant> findTop50ByPublieLeIsNullOrderByIdAsc();

    long countByPublieLeIsNull();
}
