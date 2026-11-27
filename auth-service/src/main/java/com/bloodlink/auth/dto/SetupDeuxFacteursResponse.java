package com.bloodlink.auth.dto;

/** Secret a saisir a la main (si le QR code ne passe pas) + lien otpauth:// a afficher en QR code. */
public record SetupDeuxFacteursResponse(String secret, String lienOtpauth) {
}
