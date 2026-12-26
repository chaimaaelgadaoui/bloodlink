package com.bloodlink.auth.service;

import com.bloodlink.auth.exception.OtpInvalideException;
import com.bloodlink.auth.exception.OtpRenvoiTropTotException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Codes OTP a 6 chiffres envoyes par e-mail apres un mot de passe correct (double authentification).
 * Le code n'est jamais stocke en clair (SHA-256).
 */
@Service
public class OtpService {

    private static final Logger log = LoggerFactory.getLogger(OtpService.class);

    /** Un defi en cours : l'utilisateur, l'empreinte du code, l'expiration et le nombre d'essais. */
    private record Defi(Long utilisateurId, String email, byte[] empreinte, Instant expiration,
                        Instant dernierEnvoi, int essais, boolean totp) {
    }

    /** Ce qu'on renvoie a la creation : l'identifiant du defi et la duree de validite. */
    public record NouveauDefi(String defiId, long dureeSecondes) {
    }

    private final Map<String, Defi> defis = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();
    private final long dureeSecondes;
    private final int essaisMax;
    private final long delaiRenvoiSecondes;
    private final String codeFixe;
    private final String expediteur;
    private final ObjectProvider<JavaMailSender> mailSender;

    public OtpService(@Value("${otp.duree-secondes:300}") long dureeSecondes,
                      @Value("${otp.essais-max:5}") int essaisMax,
                      @Value("${otp.delai-renvoi-secondes:30}") long delaiRenvoiSecondes,
                      @Value("${otp.code-fixe:}") String codeFixe,
                      @Value("${otp.code-fixe-autorise:false}") boolean codeFixeAutorise,
                      @Value("${otp.expediteur:}") String expediteur,
                      ObjectProvider<JavaMailSender> mailSender) {
        this.dureeSecondes = dureeSecondes;
        this.essaisMax = essaisMax;
        this.delaiRenvoiSecondes = delaiRenvoiSecondes;
        this.codeFixe = codeFixe.trim();
        if (!this.codeFixe.isEmpty()) {
            // [SCRUM-108] Un code connu de tous permettrait de se connecter a la place de n'importe qui :
            // il faut le vouloir deux fois (le code ET l'autorisation) et il est signale a chaque demarrage.
            if (!codeFixeAutorise) {
                throw new IllegalStateException("otp.code-fixe (OTP_CODE_FIXE) est defini sans otp.code-fixe-autorise "
                        + "(OTP_CODE_FIXE_AUTORISE=true) : code de connexion fixe refuse. A retirer, sauf pour des tests.");
            }
            log.warn("OTP_CODE_FIXE actif : le code de connexion est toujours le meme. Tests uniquement, jamais en production.");
        }
        this.expediteur = expediteur.trim();
        this.mailSender = mailSender;
    }

    /** Cree un defi pour un utilisateur dont le mot de passe vient d'etre verifie. */
    public NouveauDefi creer(Long utilisateurId, String email) {
        Instant maintenant = Instant.now();
        defis.values().removeIf(d -> d.expiration().isBefore(maintenant));
        String defiId = UUID.randomUUID().toString();
        String code = nouveauCode();
        defis.put(defiId, new Defi(utilisateurId, email, empreinte(code),
                maintenant.plusSeconds(dureeSecondes), maintenant, 0, false));
        envoyer(email, code);
        return new NouveauDefi(defiId, dureeSecondes);
    }

    /**
     * Defi pour un compte avec application d'authentification : aucun e-mail envoye,
     * le code sera verifie par verificateurTotp (meme limite d'essais et meme duree).
     */
    public NouveauDefi creerTotp(Long utilisateurId, String email) {
        Instant maintenant = Instant.now();
        defis.values().removeIf(d -> d.expiration().isBefore(maintenant));
        String defiId = UUID.randomUUID().toString();
        defis.put(defiId, new Defi(utilisateurId, email, null,
                maintenant.plusSeconds(dureeSecondes), maintenant, 0, true));
        return new NouveauDefi(defiId, dureeSecondes);
    }

    /** Utilisateur d'un defi TOTP en cours (sans le consommer) : sert a afficher le QR code a la 1re connexion. */
    public Long utilisateurDuDefiTotp(String defiId) {
        Defi defi = defis.get(defiId);
        if (defi == null || !defi.totp() || defi.expiration().isBefore(Instant.now())) {
            throw new OtpInvalideException("Code expire, reconnectez-vous");
        }
        return defi.utilisateurId();
    }

    /** Verifie le code. Renvoie l'id de l'utilisateur et supprime le defi (usage unique). */
    public Long verifier(String defiId, String code) {
        return verifier(defiId, code, (id, c) -> false);
    }

    /** Idem, verificateurTotp sert pour les defis TOTP (code de l'appli ou code de secours). */
    public Long verifier(String defiId, String code, BiPredicate<Long, String> verificateurTotp) {
        Defi defi = defis.get(defiId);
        if (defi == null || defi.expiration().isBefore(Instant.now())) {
            defis.remove(defiId);
            throw new OtpInvalideException("Code expire, reconnectez-vous");
        }
        boolean correct = defi.totp()
                ? verificateurTotp.test(defi.utilisateurId(), code.trim())
                : MessageDigest.isEqual(defi.empreinte(), empreinte(code.trim()));
        if (!correct) {
            int essais = defi.essais() + 1;
            if (essais >= essaisMax) {
                defis.remove(defiId);
                throw new OtpInvalideException("Trop d'essais, reconnectez-vous");
            }
            defis.put(defiId, new Defi(defi.utilisateurId(), defi.email(), defi.empreinte(),
                    defi.expiration(), defi.dernierEnvoi(), essais, defi.totp()));
            throw new OtpInvalideException("Code incorrect");
        }
        defis.remove(defiId);
        return defi.utilisateurId();
    }

    /** Envoie un nouveau code pour le meme defi (au plus une fois toutes les 30 secondes). */
    public NouveauDefi renvoyer(String defiId) {
        Instant maintenant = Instant.now();
        Defi defi = defis.get(defiId);
        if (defi == null || defi.expiration().isBefore(maintenant)) {
            defis.remove(defiId);
            throw new OtpInvalideException("Code expire, reconnectez-vous");
        }
        if (defi.totp()) {
            throw new OtpInvalideException("Utilisez le code de votre application d'authentification");
        }
        if (defi.dernierEnvoi().plusSeconds(delaiRenvoiSecondes).isAfter(maintenant)) {
            throw new OtpRenvoiTropTotException(delaiRenvoiSecondes);
        }
        String code = nouveauCode();
        defis.put(defiId, new Defi(defi.utilisateurId(), defi.email(), empreinte(code),
                maintenant.plusSeconds(dureeSecondes), maintenant, 0, false));
        envoyer(defi.email(), code);
        return new NouveauDefi(defiId, dureeSecondes);
    }

    private String nouveauCode() {
        return codeFixe.isEmpty() ? String.format("%06d", random.nextInt(1_000_000)) : codeFixe;
    }

    /**
     * Envoie le code par e-mail (Gmail). Sans adresse d'expediteur configuree,
     * le code est seulement ecrit dans les logs (mode developpement).
     */
    private void envoyer(String email, String code) {
        JavaMailSender sender = mailSender.getIfAvailable();
        if (expediteur.isEmpty() || sender == null) {
            log.info("[OTP simule] Code de connexion pour {} : {}", email, code);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(expediteur);
        message.setTo(email);
        message.setSubject("BloodLink - votre code de connexion");
        message.setText("Bonjour,\n\nVotre code de connexion BloodLink est : " + code
                + "\n\nIl est valable 5 minutes.\n"
                + "Si vous n'avez pas demande ce code, ignorez ce message.");
        sender.send(message);
        log.info("Code OTP envoye par e-mail a {}", email);
    }

    private static byte[] empreinte(String code) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
