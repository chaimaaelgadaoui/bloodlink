package com.bloodlink.donor.repository;

import com.bloodlink.donor.entity.AuditAccesDonneur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/** Journal d'audit [SCRUM-109]. Lecture filtree par l'admin via les Specifications. */
public interface AuditAccesRepository
        extends JpaRepository<AuditAccesDonneur, Long>, JpaSpecificationExecutor<AuditAccesDonneur> {

    /** Efface l'adresse IP (donnee personnelle) des lignes anterieures a la limite ; la ligne d'audit reste. */
    @Modifying
    @Transactional
    @Query("update AuditAccesDonneur a set a.adresseIp = null where a.dateAcces < :limite and a.adresseIp is not null")
    int anonymiserAdressesAvant(@Param("limite") LocalDateTime limite);
}
