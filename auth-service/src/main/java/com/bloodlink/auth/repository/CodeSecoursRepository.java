package com.bloodlink.auth.repository;

import com.bloodlink.auth.entity.CodeSecours;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.transaction.annotation.Transactional;

public interface CodeSecoursRepository extends JpaRepository<CodeSecours, Long> {

    Optional<CodeSecours> findFirstByUtilisateurIdAndEmpreinteAndUtiliseFalse(Long utilisateurId, String empreinte);

    long countByUtilisateurIdAndUtiliseFalse(Long utilisateurId);

    @Transactional
    void deleteByUtilisateurId(Long utilisateurId);
}
