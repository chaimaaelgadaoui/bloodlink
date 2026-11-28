package com.bloodlink.auth.service;

import com.bloodlink.auth.entity.TokenActivation;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.ActivationInvalideException;
import com.bloodlink.auth.repository.TokenActivationRepository;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Activation d'un compte centre cree par l'administrateur [SCRUM-251].
 * Le centre recoit un lien a usage unique et choisit LUI-MEME son mot de passe : l'admin ne le connait jamais.
 * Seule l'empreinte SHA-256 du jeton est stockee ; le lien expire (48 h par defaut).
 */
@Service
public class ActivationCompteService {

    private static final Logger log = LoggerFactory.getLogger(ActivationCompteService.class);
    private static final SecureRandom ALEATOIRE = new SecureRandom();

    private final TokenActivationRepository tokenRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final PasswordEncoder passwordEncoder;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String expediteur;
    private final String frontendUrl;
    private final long expirationHeures;

    public ActivationCompteService(TokenActivationRepository tokenRepository,
                                   UtilisateurRepository utilisateurRepository,
                                   PasswordEncoder passwordEncoder,
                                   ObjectProvider<JavaMailSender> mailSender,
                                   @Value("${spring.mail.username:}") String expediteur,
                                   @Value("${bloodlink.frontend-url:http://localhost:5173}") String frontendUrl,
                                   @Value("${bloodlink.activation.expiration-heures:48}") long expirationHeures) {
        this.tokenRepository = tokenRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        this.expediteur = expediteur == null ? "" : expediteur;
        this.frontendUrl = frontendUrl;
        this.expirationHeures = expirationHeures;
    }

    /** Cree un nouveau lien (l'ancien est supprime) et l'envoie par e-mail. Renvoie le lien (utile aux tests). */
    @Transactional
    public String envoyerLien(Utilisateur utilisateur) {
        tokenRepository.deleteByUtilisateurId(utilisateur.getId());

        byte[] octets = new byte[32];
        ALEATOIRE.nextBytes(octets);
        String jeton = Base64.getUrlEncoder().withoutPadding().encodeToString(octets);

        TokenActivation fiche = new TokenActivation();
        fiche.setUtilisateurId(utilisateur.getId());
        fiche.setTokenHash(empreinte(jeton));
        fiche.setDateExpiration(LocalDateTime.now().plusHours(expirationHeures));
        tokenRepository.save(fiche);

        String lien = frontendUrl + "/activer-compte?token=" + jeton;
        envoyerEmail(utilisateur, lien);
        return lien;
    }

    /** Le centre choisit son mot de passe : le compte devient utilisable, le lien ne sert plus. */
    @Transactional
    public void activer(String jeton, String motDePasse) {
        TokenActivation fiche = tokenRepository.findByTokenHash(empreinte(jeton.trim()))
                .orElseThrow(() -> new ActivationInvalideException("Lien d'activation invalide ou deja utilise"));
        if (fiche.getDateExpiration().isBefore(LocalDateTime.now())) {
            tokenRepository.delete(fiche);
            throw new ActivationInvalideException("Lien d'activation expire : demandez un nouveau lien a l'administrateur");
        }
        Utilisateur utilisateur = utilisateurRepository.findById(fiche.getUtilisateurId())
                .orElseThrow(() -> new ActivationInvalideException("Lien d'activation invalide ou deja utilise"));

        utilisateur.setMotDePasse(passwordEncoder.encode(motDePasse)); // BCrypt, jamais en clair
        utilisateur.setEmailVerifie(true); // le centre a prouve qu'il recoit les e-mails de cette adresse
        utilisateurRepository.save(utilisateur);
        tokenRepository.delete(fiche); // usage unique
        log.info("Compte centre {} active par son proprietaire", utilisateur.getId());
    }

    private void envoyerEmail(Utilisateur utilisateur, String lien) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null || expediteur.isBlank()) {
            // Developpement sans Gmail : meme principe que le code de verification [verification email]
            log.info("Envoi d'email desactive (MAIL_USERNAME absent). Lien d'activation [DEV] pour l'utilisateur {} : {}",
                    utilisateur.getId(), lien);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(expediteur);
        message.setTo(utilisateur.getEmail());
        message.setSubject("BloodLink : activez le compte de votre centre");
        message.setText("Bonjour " + utilisateur.getNom() + ",\n\n"
                + "L'administrateur BloodLink a cree le compte de votre centre.\n"
                + "Pour choisir votre mot de passe et activer le compte, ouvrez ce lien (valable "
                + expirationHeures + " heures, utilisable une seule fois) :\n\n"
                + lien + "\n\n"
                + "Si vous n'attendiez pas ce message, ignorez-le.\n\nL'equipe BloodLink");
        try {
            sender.send(message);
            log.info("Lien d'activation envoye par e-mail au compte centre {}", utilisateur.getId());
        } catch (MailException e) {
            // Le compte reste cree : l'admin pourra renvoyer le lien (POST /api/admin/centres/{id}/renvoyer-activation)
            log.warn("Echec d'envoi du lien d'activation au compte centre {} : {}", utilisateur.getId(), e.getMessage());
        }
    }

    /** Empreinte SHA-256 (hexadecimal) du jeton : c'est elle qui est stockee, jamais le jeton. */
    static String empreinte(String jeton) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(jeton.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }
}
