package com.bloodlink.auth.dto;

/** Reponse du login : le mot de passe est bon, il reste a saisir le code OTP recu par e-mail. */
public record OtpDefiResponse(
        boolean otpRequis,
        String defiId,
        String email,
        long expiresIn,
        // EMAIL : code envoye par e-mail ; TOTP : code de l'application d'authentification
        String methode
) {
    public static final String METHODE_EMAIL = "EMAIL";
    public static final String METHODE_TOTP = "TOTP";
    // 1re connexion : l'appli n'est pas encore configuree, il faut scanner le QR code
    public static final String METHODE_TOTP_SETUP = "TOTP_SETUP";
}
