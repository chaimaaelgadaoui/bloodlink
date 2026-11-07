package com.bloodlink.center.repository;

import java.util.List;
import java.util.Optional;

import com.bloodlink.center.entity.GroupeSanguin;
import com.bloodlink.center.entity.StockSang;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockSangRepository extends JpaRepository<StockSang, Long> {

    /** Les stocks saisis d'un centre [SCRUM-67]. */
    List<StockSang> findByCentreId(Long centreId);

    /** Le stock d'un centre pour un groupe : unique (centre, groupe) [SCRUM-67]. */
    Optional<StockSang> findByCentreIdAndGroupeSanguin(Long centreId, GroupeSanguin groupeSanguin);
}
