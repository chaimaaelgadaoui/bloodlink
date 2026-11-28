package com.bloodlink.auth.service;

import com.bloodlink.auth.dto.ActivationDeuxFacteursResponse;
import com.bloodlink.auth.dto.SetupDeuxFacteursResponse;
import com.bloodlink.auth.dto.StatutDeuxFacteursResponse;
import com.bloodlink.auth.entity.CodeSecours;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.DeuxFacteursException;
import com.bloodlink.auth.repository.CodeSecoursRepository;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.OptionalLong;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Double authentification par application (Google / Microsoft Authenticator) :
 * configuration (QR code), activation, desactivation, codes de secours,
 * et verification du code a la connexion.
 */
@Service
public class DeuxFacteursService {

    private static final Logger log = LoggerFactory.getLogger(DeuxFacteursService.class);
    static final int NOMBRE_CODES_SECOURS = 10;
    // Sans 0/O, 1/I/L : pas de confusion a la lecture
    private static final String ALPHABET_SECOURS = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    private final UtilisateurRepository utilisateurRepository;
    private final CodeSecoursRepository codeSecoursRepository;
    private final TotpService totpService;
    private final ChiffrementService chiffrementService;
    private final String emetteur;
    private final SecureRandom random = new SecureRandom();
    // Codes de secours generes a la 1re connexion : retires par AuthService juste apres (une seule fois)
    private final Map<Long, List<String>> codesAMontrer = new ConcurrentHashMap<>();

    public DeuxFacteursService(UtilisateurRepository utilisateurRepository,
                               CodeSecoursRepository codeSecoursRepository,
                               TotpService totpService,
                               ChiffrementService chiffrementService,
                               @Value("${totp.emetteur:BloodLink}") String emetteur) {
        this.utilisateurRepository = utilisateurRepository;
        this.codeSecoursRepository = codeSecoursRepository;
        this.totpService = totpService;
        this.chiffrementService = chiffrementService;
        this.emetteur = emetteur;
    }

    public StatutDeuxFacteursResponse statut(Long utilisateurId) {
        Utilisateur u = charger(utilisateurId);
        return new StatutDeuxFacteursResponse(u.isTotpActive(),
                u.isTotpActive() ? codeSecoursRepository.countByUtilisateurIdAndUtiliseFalse(utilisateurId) : 0);
    }

    /** Etape 1 : nouveau secret (chiffre en base, pas encore actif) + lien pour le QR code. */
    @Transactional
    public SetupDeuxFacteursResponse configurer(Long utilisateurId) {
        Utilisateur u = charger(utilisateurId);
        if (u.isTotpActive()) {
            throw new DeuxFacteursException(HttpStatus.CONFLICT, "La double authentification est deja activee");
        }
        String secret = totpService.nouveauSecret();
        u.setTotpSecretChiffre(chiffrementService.chiffrer(secret));
        u.setTotpDernierCreneau(-1L);
        utilisateurRepository.save(u);
        return new SetupDeuxFacteursResponse(secret, totpService.lienOtpauth(emetteur, u.getEmail(), secret));
    }

    /**
     * 1re connexion (2FA obligatoire) : le compte n'a pas encore d'appli. On reutilise le secret deja
     * genere s'il existe, pour que le QR code reste le meme si la page est rechargee.
     */
    @Transactional
    public SetupDeuxFacteursResponse configurerPourConnexion(Long utilisateurId) {
        Utilisateur u = charger(utilisateurId);
        if (u.isTotpActive()) {
            throw new DeuxFacteursException(HttpStatus.CONFLICT, "La double authentification est deja activee");
        }
        String secret;
        if (u.getTotpSecretChiffre() == null) {
            secret = totpService.nouveauSecret();
            u.setTotpSecretChiffre(chiffrementService.chiffrer(secret));
            u.setTotpDernierCreneau(-1L);
            utilisateurRepository.save(u);
        } else {
            secret = secret(u);
        }
        return new SetupDeuxFacteursResponse(secret, totpService.lienOtpauth(emetteur, u.getEmail(), secret));
    }

    /** Codes de secours crees a la 1re connexion (une seule lecture), ou null. */
    public List<String> retirerCodesAMontrer(Long utilisateurId) {
        return codesAMontrer.remove(utilisateurId);
    }

    /** Etape 2 : le 1er code de l'appli confirme le scan -> activation + codes de secours (affiches une seule fois). */
    @Transactional
    public ActivationDeuxFacteursResponse activer(Long utilisateurId, String code) {
        Utilisateur u = charger(utilisateurId);
        if (u.isTotpActive()) {
            throw new DeuxFacteursException(HttpStatus.CONFLICT, "La double authentification est deja activee");
        }
        if (u.getTotpSecretChiffre() == null) {
            throw new DeuxFacteursException(HttpStatus.BAD_REQUEST, "Scannez d'abord le QR code (configuration)");
        }
        OptionalLong creneau = totpService.verifier(secret(u), code, u.getTotpDernierCreneau());
        if (creneau.isEmpty()) {
            signalerRefus(utilisateurId);
            throw new DeuxFacteursException(HttpStatus.BAD_REQUEST, "Code incorrect");
        }
        u.setTotpActive(true);
        u.setTotpDernierCreneau(creneau.getAsLong());
        utilisateurRepository.save(u);
        List<String> codes = regenererCodesSecours(utilisateurId);
        log.info("Double authentification activee pour l'utilisateur {}", utilisateurId);
        return new ActivationDeuxFacteursResponse(codes);
    }

    /** Desactivation : il faut un code valide (appli ou code de secours). */
    @Transactional
    public void desactiver(Long utilisateurId, String code) {
        Utilisateur u = charger(utilisateurId);
        if (!u.isTotpActive()) {
            throw new DeuxFacteursException(HttpStatus.BAD_REQUEST, "La double authentification n'est pas activee");
        }
        if (!verifierCode(u, code)) {
            throw new DeuxFacteursException(HttpStatus.BAD_REQUEST, "Code incorrect");
        }
        u.setTotpActive(false);
        u.setTotpSecretChiffre(null);
        u.setTotpDernierCreneau(-1L);
        utilisateurRepository.save(u);
        codeSecoursRepository.deleteByUtilisateurId(utilisateurId);
        log.info("Double authentification desactivee pour l'utilisateur {}", utilisateurId);
    }

    /** Connexion : code de l'appli (6 chiffres) ou code de secours (XXXXX-XXXXX, usage unique). */
    @Transactional
    public boolean verifierCodeConnexion(Long utilisateurId, String code) {
        Utilisateur u = charger(utilisateurId);
        if (!u.isTotpActive()) {
            return activerDepuisConnexion(u, code);
        }
        return verifierCode(u, code);
    }

    /** 1re connexion : le 1er code de l'appli confirme le scan et active la 2FA. */
    private boolean activerDepuisConnexion(Utilisateur u, String code) {
        if (u.getTotpSecretChiffre() == null || code == null || !code.trim().matches("\\d{6}")) {
            return false;
        }
        OptionalLong creneau = totpService.verifier(secret(u), code.trim(), u.getTotpDernierCreneau());
        if (creneau.isEmpty()) {
            signalerRefus(u.getId());
            return false;
        }
        u.setTotpActive(true);
        u.setTotpDernierCreneau(creneau.getAsLong());
        utilisateurRepository.save(u);
        codesAMontrer.put(u.getId(), regenererCodesSecours(u.getId()));
        log.info("Double authentification activee a la premiere connexion pour l'utilisateur {}", u.getId());
        return true;
    }

    // En cas de code refuse, l'heure du serveur aide a reperer un decalage d'horloge (PC ou telephone)
    private void signalerRefus(Long utilisateurId) {
        log.warn("Code de l'application refuse pour l'utilisateur {} (heure du serveur : {})",
                utilisateurId, Instant.now());
    }

    private boolean verifierCode(Utilisateur u, String code) {
        if (code == null) {
            return false;
        }
        String propre = code.trim();
        if (propre.matches("\\d{6}")) {
            OptionalLong creneau = totpService.verifier(secret(u), propre, u.getTotpDernierCreneau());
            if (creneau.isEmpty()) {
                signalerRefus(u.getId());
                return false;
            }
            u.setTotpDernierCreneau(creneau.getAsLong());
            utilisateurRepository.save(u);
            return true;
        }
        String normalise = propre.replace("-", "").toUpperCase(Locale.ROOT);
        return codeSecoursRepository
                .findFirstByUtilisateurIdAndEmpreinteAndUtiliseFalse(u.getId(), empreinte(u.getId(), normalise))
                .map(c -> {
                    c.marquerUtilise();
                    codeSecoursRepository.save(c);
                    log.info("Code de secours utilise par l'utilisateur {}", u.getId());
                    return true;
                })
                .orElse(false);
    }

    private List<String> regenererCodesSecours(Long utilisateurId) {
        codeSecoursRepository.deleteByUtilisateurId(utilisateurId);
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < NOMBRE_CODES_SECOURS; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < 10; j++) {
                sb.append(ALPHABET_SECOURS.charAt(random.nextInt(ALPHABET_SECOURS.length())));
            }
            String brut = sb.toString();
            codeSecoursRepository.save(new CodeSecours(utilisateurId, empreinte(utilisateurId, brut)));
            codes.add(brut.substring(0, 5) + "-" + brut.substring(5));
        }
        return codes;
    }

    private String secret(Utilisateur u) {
        return chiffrementService.dechiffrer(u.getTotpSecretChiffre());
    }

    private Utilisateur charger(Long utilisateurId) {
        return utilisateurRepository.findById(utilisateurId)
                .orElseThrow(() -> new DeuxFacteursException(HttpStatus.UNAUTHORIZED, "Compte introuvable"));
    }

    static String empreinte(Long utilisateurId, String code) {
        try {
            byte[] h = MessageDigest.getInstance("SHA-256")
                    .digest((utilisateurId + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(h);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
