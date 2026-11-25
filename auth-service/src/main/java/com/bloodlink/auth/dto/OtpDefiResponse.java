package com.bloodlink.auth.dto;

/** Reponse du login : le mot de passe est bon, il reste a saisir le code OTP recu par e-mail. */
public record OtpDefiResponse(
        boolean otpRequis,
        String defiId,
        String email,
        long expiresIn
) {
}
