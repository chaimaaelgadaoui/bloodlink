package com.bloodlink.donor.repository;

import com.bloodlink.donor.entity.AuditAccesDonneur;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/** Journal d'audit [SCRUM-109]. Lecture filtree par l'admin via les Specifications. */
public interface AuditAccesRepository
        extends JpaRepository<AuditAccesDonneur, Long>, JpaSpecificationExecutor<AuditAccesDonneur> {
}
