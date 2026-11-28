package com.bloodlink.auth.repository;

import java.util.List;
import com.bloodlink.auth.entity.Role;

import com.bloodlink.auth.entity.Utilisateur;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UtilisateurRepository extends JpaRepository<Utilisateur, Long> {

    Optional<Utilisateur> findByEmail(String email);

    boolean existsByEmail(String email);

    /** [SCRUM-251] Comptes d'un role (ex. CENTRE pour l'administrateur), tries par nom. */
    List<Utilisateur> findByRoleOrderByNomAsc(Role role);
}