package com.bloodlink.auth.config;

import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.repository.UtilisateurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Cree le premier compte ADMIN au demarrage [SCRUM-251].
 * L'e-mail et le mot de passe viennent UNIQUEMENT des variables d'environnement
 * ADMIN_EMAIL et ADMIN_MOT_DE_PASSE (infra/.env, jamais commite) : rien n'est ecrit en dur dans le code.
 * - variables vides : aucun admin n'est cree (rien ne change) ;
 * - compte deja present : il n'est jamais modifie (le mot de passe n'est pas ecrase a chaque redemarrage).
 */
@Component
public class AdminInitialisation implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminInitialisation.class);

    /** Longueur minimale du mot de passe admin (compte le plus sensible de la plateforme). */
    static final int LONGUEUR_MIN_MOT_DE_PASSE = 12;

    private final UtilisateurRepository utilisateurRepository;
    private final PasswordEncoder passwordEncoder;
    private final String email;
    private final String motDePasse;

    public AdminInitialisation(UtilisateurRepository utilisateurRepository,
                               PasswordEncoder passwordEncoder,
                               @Value("${ADMIN_EMAIL:}") String email,
                               @Value("${ADMIN_MOT_DE_PASSE:}") String motDePasse) {
        this.utilisateurRepository = utilisateurRepository;
        this.passwordEncoder = passwordEncoder;
        this.email = email == null ? "" : email.trim().toLowerCase();
        this.motDePasse = motDePasse == null ? "" : motDePasse;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isEmpty() || motDePasse.isEmpty()) {
            log.info("ADMIN_EMAIL / ADMIN_MOT_DE_PASSE absents : aucun compte administrateur cree au demarrage");
            return;
        }
        if (motDePasse.length() < LONGUEUR_MIN_MOT_DE_PASSE) {
            log.warn("ADMIN_MOT_DE_PASSE trop court (minimum {} caracteres) : compte administrateur NON cree",
                    LONGUEUR_MIN_MOT_DE_PASSE);
            return;
        }
        if (utilisateurRepository.existsByEmail(email)) {
            log.info("Le compte administrateur {} existe deja : il n'est pas modifie", email);
            return;
        }

        Utilisateur admin = new Utilisateur();
        admin.setNom("Administrateur BloodLink");
        admin.setEmail(email);
        admin.setMotDePasse(passwordEncoder.encode(motDePasse)); // BCrypt, jamais stocke en clair
        admin.setRole(Role.ADMIN);
        admin.setEmailVerifie(true); // adresse fournie par l'equipe : pas de code de verification
        utilisateurRepository.save(admin);
        // Le mot de passe n'est jamais ecrit dans les logs
        log.info("Compte administrateur cree au demarrage : {}", email);
    }
}
