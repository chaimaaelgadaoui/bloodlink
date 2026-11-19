package com.bloodlink.auth.service;

import com.bloodlink.auth.entity.TokenVerification;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.repository.TokenVerificationRepository;
import com.bloodlink.auth.repository.UtilisateurRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

/** Verification de l'email : code a 6 chiffres envoye par email, valable quelques minutes, 5 essais max [verification email]. */
@Service
public class VerificationEmailService {

    public enum ResultatVerification { OK, INVALIDE, EXPIRE, TROP_D_ESSAIS }

    private static final Logger log = LoggerFactory.getLogger(VerificationEmailService.class);
    private static final SecureRandom ALEATOIRE = new SecureRandom();
    private static final Duration DELAI_ENTRE_ENVOIS = Duration.ofMinutes(1);
    private static final int ESSAIS_MAX = 5;

    private final TokenVerificationRepository tokenRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final JavaMailSender mailSender;
    private final String expediteur;
    private final long expirationMinutes;

    public VerificationEmailService(TokenVerificationRepository tokenRepository,
                                    UtilisateurRepository utilisateurRepository,
                                    JavaMailSender mailSender,
                                    @Value("${spring.mail.username:}") String expediteur,
                                    @Value("${bloodlink.verification.expiration-minutes:5}") long expirationMinutes) {
        this.tokenRepository = tokenRepository;
        this.utilisateurRepository = utilisateurRepository;
        this.mailSender = mailSender;
        this.expediteur = expediteur;
        this.expirationMinutes = expirationMinutes;
    }

    /** Cree un nouveau code (l'ancien est supprime) et l'envoie par email. */
    @Transactional
    public void envoyerCode(Utilisateur utilisateur) {
        tokenRepository.deleteByUtilisateurId(utilisateur.getId());

        String code = genererCode();
        TokenVerification fiche = new TokenVerification();
        fiche.setUtilisateurId(utilisateur.getId());
        fiche.setTokenHash(empreinte(utilisateur.getId(), code));
        fiche.setDateExpiration(LocalDateTime.now().plusMinutes(expirationMinutes));
        tokenRepository.save(fiche);

        envoyerEmail(utilisateur, code);
    }

    /** Le donneur tape le code recu. Le code ne sert qu'une fois ; apres 5 essais faux il est supprime. */
    @Transactional
    public ResultatVerification verifier(String emailBrut, String codeBrut) {
        if (emailBrut == null || codeBrut == null) {
            return ResultatVerification.INVALIDE;
        }
        Optional<Utilisateur> utilisateur = utilisateurRepository.findByEmail(emailBrut.trim().toLowerCase());
        if (utilisateur.isEmpty() || utilisateur.get().isEmailVerifie()) {
            return ResultatVerification.INVALIDE;
        }
        Long id = utilisateur.get().getId();
        Optional<TokenVerification> trouve = tokenRepository.findFirstByUtilisateurIdOrderByDateCreationDesc(id);
        if (trouve.isEmpty()) {
            return ResultatVerification.INVALIDE;
        }
        TokenVerification fiche = trouve.get();
        if (fiche.estExpire(LocalDateTime.now())) {
            tokenRepository.delete(fiche);
            return ResultatVerification.EXPIRE;
        }
        if (!memeEmpreinte(fiche.getTokenHash(), empreinte(id, codeBrut.trim()))) {
            fiche.ajouterTentative();
            if (fiche.getTentatives() >= ESSAIS_MAX) {
                tokenRepository.delete(fiche);
                log.warn("Code de verification bloque apres {} essais pour l'utilisateur {}", ESSAIS_MAX, id);
                return ResultatVerification.TROP_D_ESSAIS;
            }
            return ResultatVerification.INVALIDE;
        }
        utilisateur.get().setEmailVerifie(true);
        tokenRepository.deleteByUtilisateurId(id);
        log.info("Email verifie pour l'utilisateur {}", id);
        return ResultatVerification.OK;
    }

    /** "Je n'ai pas recu le code" : ne revele jamais si le compte existe. 1 envoi par minute maximum. */
    @Transactional
    public void renvoyer(String emailBrut) {
        if (emailBrut == null || emailBrut.isBlank()) {
            return;
        }
        String email = emailBrut.trim().toLowerCase();
        utilisateurRepository.findByEmail(email)
                .filter(u -> !u.isEmailVerifie())
                .ifPresent(u -> {
                    boolean tropRecent = tokenRepository
                            .findFirstByUtilisateurIdOrderByDateCreationDesc(u.getId())
                            .map(t -> t.getDateCreation().isAfter(LocalDateTime.now().minus(DELAI_ENTRE_ENVOIS)))
                            .orElse(false);
                    if (tropRecent) {
                        log.info("Renvoi ignore pour l'utilisateur {} : dernier envoi il y a moins d'une minute", u.getId());
                        return;
                    }
                    envoyerCode(u);
                });
    }

    private void envoyerEmail(Utilisateur utilisateur, String code) {
        if (expediteur == null || expediteur.isBlank()) {
            // Developpement sans Gmail configure : le code est affiche dans les logs (jamais en production)
            log.warn("Envoi d'email desactive (MAIL_USERNAME absent). Code de verification [DEV] pour l'utilisateur {} : {}", utilisateur.getId(), code);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(expediteur);
        message.setTo(utilisateur.getEmail());
        message.setSubject("BloodLink : votre code de verification " + code);
        message.setText("Bonjour " + utilisateur.getNom() + ",\n\n"
                + "Votre code de verification BloodLink est :\n\n"
                + "        " + code + "\n\n"
                + "Il est valable " + expirationMinutes + " minutes. Saisissez-le dans l'application pour activer votre compte.\n\n"
                + "Ne communiquez jamais ce code : l'equipe BloodLink ne vous le demandera jamais.\n"
                + "Si vous n'etes pas a l'origine de cette inscription, ignorez simplement cet email.\n\n"
                + "L'equipe BloodLink");
        try {
            mailSender.send(message);
            log.info("Code de verification envoye a l'utilisateur {}", utilisateur.getId());
        } catch (MailException e) {
            // L'inscription n'est pas bloquee : l'utilisateur pourra demander un nouveau code
            log.error("Echec de l'envoi du code de verification a l'utilisateur {}", utilisateur.getId(), e);
        }
    }

    private static String genererCode() {
        return String.format("%06d", ALEATOIRE.nextInt(1_000_000));
    }

    // L'id du compte est inclus : deux comptes avec le meme code n'ont pas la meme empreinte
    private static String empreinte(Long utilisateurId, String code) {
        try {
            byte[] octets = MessageDigest.getInstance("SHA-256")
                    .digest((utilisateurId + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(octets);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 indisponible", e);
        }
    }

    // Comparaison en temps constant
    private static boolean memeEmpreinte(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }
}