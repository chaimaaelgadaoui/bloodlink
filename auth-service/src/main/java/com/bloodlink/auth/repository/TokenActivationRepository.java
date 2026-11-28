package com.bloodlink.auth.repository;

import com.bloodlink.auth.entity.TokenActivation;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/** Liens d'activation des comptes centre [SCRUM-251]. */
public interface TokenActivationRepository extends JpaRepository<TokenActivation, Long> {

    Optional<TokenActivation> findByTokenHash(String tokenHash);

    /** Un seul lien valable par compte : l'ancien est supprime quand un nouveau est envoye. */
    void deleteByUtilisateurId(Long utilisateurId);
}
