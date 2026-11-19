package com.bloodlink.auth.service;

import com.bloodlink.auth.dto.AuthResponse;
import com.bloodlink.auth.dto.LoginRequest;
import com.bloodlink.auth.dto.RegisterRequest;
import com.bloodlink.auth.dto.UtilisateurResponse;
import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.EmailDejaUtiliseException;
import com.bloodlink.auth.exception.EmailNonVerifieException;
import com.bloodlink.auth.exception.IdentifiantsInvalidesException;
import com.bloodlink.auth.exception.RoleNonAutoriseException;
import com.bloodlink.auth.repository.UtilisateurRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UtilisateurRepository utilisateurRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final VerificationEmailService verificationEmailService;

    public AuthService(UtilisateurRepository utilisateurRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       VerificationEmailService verificationEmailService) {
        this.utilisateurRepository = utilisateurRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.verificationEmailService = verificationEmailService;
    }

    @Transactional
    public UtilisateurResponse register(RegisterRequest request) {
        // 1. Personne ne peut s'inscrire lui-meme comme ADMIN
        if (request.role() == Role.ADMIN) {
            throw new RoleNonAutoriseException(request.role().name());
        }

        // 2. Email unique (on normalise : minuscules, sans espaces)
        String email = request.email().trim().toLowerCase();
        if (utilisateurRepository.existsByEmail(email)) {
            throw new EmailDejaUtiliseException(email);
        }

        // 3. Mot de passe hache avec BCrypt, jamais stocke en clair
        Utilisateur utilisateur = new Utilisateur();
        utilisateur.setNom(request.nom().trim());
        utilisateur.setEmail(email);
        utilisateur.setMotDePasse(passwordEncoder.encode(request.password()));
        utilisateur.setRole(request.role());
        utilisateur.setEmailVerifie(false); // compte inactif avant le clic sur le lien [verification email]

        // 4. Enregistrement dans auth_db
        Utilisateur sauvegarde = utilisateurRepository.save(utilisateur);

        // 5. Envoi du code de verification par email [verification email]
        verificationEmailService.envoyerCode(sauvegarde);
        return new UtilisateurResponse(
                sauvegarde.getId(),
                sauvegarde.getNom(),
                sauvegarde.getEmail(),
                sauvegarde.getRole());
    }

    public AuthResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();

        // Meme erreur si l'email n'existe pas OU si le mot de passe est faux
        Utilisateur utilisateur = utilisateurRepository.findByEmail(email)
                .orElseThrow(IdentifiantsInvalidesException::new);

        if (!passwordEncoder.matches(request.password(), utilisateur.getMotDePasse())) {
            throw new IdentifiantsInvalidesException();
        }

        // Mot de passe correct mais email pas encore confirme -> 403 [verification email]
        if (!utilisateur.isEmailVerifie()) {
            throw new EmailNonVerifieException();
        }

        String token = jwtService.generateToken(utilisateur);
        return new AuthResponse(
                token,
                "Bearer",
                utilisateur.getId(),
                utilisateur.getEmail(),
                utilisateur.getRole(),
                jwtService.getExpirationMs() / 1000);
    }
}