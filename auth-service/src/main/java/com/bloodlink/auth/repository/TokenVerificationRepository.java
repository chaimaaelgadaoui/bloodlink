package com.bloodlink.auth.repository;

import com.bloodlink.auth.entity.TokenVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface TokenVerificationRepository extends JpaRepository<TokenVerification, Long> {

    Optional<TokenVerification> findByTokenHash(String tokenHash);

    // Dernier lien envoye : sert a limiter les renvois (1 par minute)
    Optional<TokenVerification> findFirstByUtilisateurIdOrderByDateCreationDesc(Long utilisateurId);

    // Un seul lien valide a la fois par utilisateur
    long deleteByUtilisateurId(Long utilisateurId);
}