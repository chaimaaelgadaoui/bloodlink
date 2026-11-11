package com.bloodlink.donor.repository;

import com.bloodlink.donor.entity.DocumentDonneur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DocumentDonneurRepository extends JpaRepository<DocumentDonneur, Long> {

    // Toujours chercher par id ET proprietaire : un donneur ne voit que ses documents [SCRUM-74]
    Optional<DocumentDonneur> findByIdAndDonneurId(Long id, Long donneurId);

    List<DocumentDonneur> findByDonneurIdOrderByDateDepotDesc(Long donneurId);
}