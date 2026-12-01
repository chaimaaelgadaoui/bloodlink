package com.bloodlink.auth.service;

import com.bloodlink.auth.dto.AuthResponse;
import com.bloodlink.auth.dto.LoginRequest;
import com.bloodlink.auth.dto.OtpDefiResponse;
import com.bloodlink.auth.dto.RegisterRequest;
import com.bloodlink.auth.dto.UtilisateurResponse;
import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.EmailDejaUtiliseException;
import com.bloodlink.auth.exception.CompteDesactiveException;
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
    private final OtpService otpService;
    private final VerificationEmailService verificationEmailService;
    private final DeuxFacteursService deuxFacteursService;
    private final boolean totpObligatoire;

    public AuthService(UtilisateurRepository utilisateurRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService,
                       OtpService otpService,
                       VerificationEmailService verificationEmailService,
                       DeuxFacteursService deuxFacteursService,
                       @org.springframework.beans.factory.annotation.Value("${totp.obligatoire:true}") boolean totpObligatoire) {
        this.utilisateurRepository = utilisateurRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.otpService = otpService;
        this.verificationEmailService = verificationEmailService;
        this.deuxFacteursService = deuxFacteursService;
        this.totpObligatoire = totpObligatoire;
    }

    @Transactional
    public UtilisateurResponse register(RegisterRequest request) {
        // [SCRUM-246] Role DONNEUR par defaut si le role est absent
        Role role = request.role() == null ? Role.DONNEUR : request.role();

        // 1. Personne ne peut s'inscrire lui-meme comme ADMIN
        if (role == Role.ADMIN) {
            throw new RoleNonAutoriseException(role.name());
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
        utilisateur.setRole(role);
        utilisateur.setEmailVerifie(false); // compte inactif tant que le code recu par email n'est pas saisi [verification email]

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

    /**
     * Connexion, etape 1 : verifie le mot de passe puis envoie un code OTP par e-mail.
     * Aucun JWT ici : il faut d'abord saisir le code (etape 2, verifierOtp).
     */
    public OtpDefiResponse login(LoginRequest request) {
        String email = request.email().trim().toLowerCase();

        // Meme erreur si l'email n'existe pas OU si le mot de passe est faux
        Utilisateur utilisateur = utilisateurRepository.findByEmail(email)
                .orElseThrow(IdentifiantsInvalidesException::new);

        if (!passwordEncoder.matches(request.password(), utilisateur.getMotDePasse())) {
            throw new IdentifiantsInvalidesException();
        }

        // Mot de passe correct mais email pas encore confirme -> 403 [verification email]
        // [SCRUM-251] Compte desactive par l'admin : connexion refusee (403), donnees conservees.
        // Verifie APRES le mot de passe : sans le bon mot de passe, on ne revele pas l'etat du compte.
        if (!utilisateur.isActif()) {
            throw new CompteDesactiveException();
        }

        if (!utilisateur.isEmailVerifie()) {
            throw new EmailNonVerifieException();
        }

        // Application d'authentification : jamais d'e-mail. Si elle n'est pas encore configuree et que la
        // 2FA est obligatoire (totp.obligatoire), le QR code est montre a cette 1re connexion.
        if (utilisateur.isTotpActive() || totpObligatoire) {
            OtpService.NouveauDefi defi = otpService.creerTotp(utilisateur.getId(), utilisateur.getEmail());
            return new OtpDefiResponse(true, defi.defiId(), null, defi.dureeSecondes(),
                    utilisateur.isTotpActive() ? OtpDefiResponse.METHODE_TOTP : OtpDefiResponse.METHODE_TOTP_SETUP);
        }
        OtpService.NouveauDefi defi = otpService.creer(utilisateur.getId(), utilisateur.getEmail());
        return new OtpDefiResponse(true, defi.defiId(), masquer(utilisateur.getEmail()), defi.dureeSecondes(),
                OtpDefiResponse.METHODE_EMAIL);
    }

    /** Connexion, etape 2 : code OTP correct -> JWT. */
    public AuthResponse verifierOtp(String defiId, String code) {
        Long utilisateurId = otpService.verifier(defiId, code, deuxFacteursService::verifierCodeConnexion);
        Utilisateur utilisateur = utilisateurRepository.findById(utilisateurId)
                .orElseThrow(IdentifiantsInvalidesException::new);

        String token = jwtService.generateToken(utilisateur);
        return new AuthResponse(
                token,
                "Bearer",
                utilisateur.getId(),
                utilisateur.getEmail(),
                utilisateur.getRole(),
                jwtService.getExpirationMs() / 1000,
                deuxFacteursService.retirerCodesAMontrer(utilisateur.getId()));
    }

    /** Envoie un nouveau code pour un defi en cours. */
    public OtpDefiResponse renvoyerOtp(String defiId) {
        OtpService.NouveauDefi defi = otpService.renvoyer(defiId);
        return new OtpDefiResponse(true, defi.defiId(), null, defi.dureeSecondes(), OtpDefiResponse.METHODE_EMAIL);
    }

    /** "soukaina.bachir@gmail.com" -> "s***r@gmail.com" : on montre ou le code est parti, sans tout reveler. */
    static String masquer(String email) {
        int arobase = email.indexOf('@');
        if (arobase <= 1) {
            return email;
        }
        String nom = email.substring(0, arobase);
        return nom.charAt(0) + "***" + nom.charAt(nom.length() - 1) + email.substring(arobase);
    }
}