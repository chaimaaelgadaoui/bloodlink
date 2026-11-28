package com.bloodlink.auth.service;

import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.OptionalLong;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Codes TOTP (RFC 6238) compatibles Google Authenticator / Microsoft Authenticator :
 * HMAC-SHA1, 6 chiffres, periode de 30 secondes. Implementation volontairement courte
 * (pas de bibliotheque externe : l'algorithme tient en quelques lignes et est teste
 * avec les vecteurs officiels de la RFC).
 */
@Service
public class TotpService {

    static final int PERIODE_SECONDES = 30;
    static final int CHIFFRES = 6;
    /** Tolerance : le creneau precedent et le suivant sont acceptes (+/- 30 s de decalage d'horloge). */
    static final int TOLERANCE_CRENEAUX = 1;
    private static final String ALPHABET_BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";

    private final SecureRandom random = new SecureRandom();
    private final Clock horloge;

    @Autowired
    public TotpService() {
        this(Clock.systemUTC());
    }

    TotpService(Clock horloge) {
        this.horloge = horloge;
    }

    /** Nouveau secret aleatoire de 160 bits, encode en Base32 (format attendu par les applis). */
    public String nouveauSecret() {
        byte[] octets = new byte[20];
        random.nextBytes(octets);
        return base32(octets);
    }

    /** Lien otpauth:// a mettre dans le QR code. */
    public String lienOtpauth(String emetteur, String compte, String secret) {
        String label = encoder(emetteur) + ":" + encoder(compte);
        return "otpauth://totp/" + label + "?secret=" + secret + "&issuer=" + encoder(emetteur)
                + "&algorithm=SHA1&digits=" + CHIFFRES + "&period=" + PERIODE_SECONDES;
    }

    /**
     * Verifie un code a 6 chiffres. Renvoie le numero du creneau accepte (pour l'anti-rejeu)
     * ou vide si le code est faux. Un creneau deja utilise (<= dernierCreneau) est refuse.
     */
    public OptionalLong verifier(String secret, String code, long dernierCreneau) {
        if (code == null || !code.matches("\\d{" + CHIFFRES + "}")) {
            return OptionalLong.empty();
        }
        byte[] cle = decoderBase32(secret);
        long creneauActuel = horloge.instant().getEpochSecond() / PERIODE_SECONDES;
        for (long c = creneauActuel - TOLERANCE_CRENEAUX; c <= creneauActuel + TOLERANCE_CRENEAUX; c++) {
            boolean egal = MessageDigest.isEqual(
                    calculer(cle, c).getBytes(StandardCharsets.US_ASCII),
                    code.getBytes(StandardCharsets.US_ASCII));
            if (egal && c > dernierCreneau) {
                return OptionalLong.of(c);
            }
        }
        return OptionalLong.empty();
    }

    /** Code pour un creneau donne (RFC 4226 : troncature dynamique). */
    static String calculer(byte[] cle, long creneau) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(cle, "HmacSHA1"));
            byte[] h = mac.doFinal(ByteBuffer.allocate(8).putLong(creneau).array());
            int decalage = h[h.length - 1] & 0x0f;
            int binaire = ((h[decalage] & 0x7f) << 24) | ((h[decalage + 1] & 0xff) << 16)
                    | ((h[decalage + 2] & 0xff) << 8) | (h[decalage + 3] & 0xff);
            return String.format("%0" + CHIFFRES + "d", binaire % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA1 indisponible", e);
        }
    }

    static String base32(byte[] octets) {
        StringBuilder sb = new StringBuilder();
        int tampon = 0;
        int bits = 0;
        for (byte b : octets) {
            tampon = (tampon << 8) | (b & 0xff);
            bits += 8;
            while (bits >= 5) {
                sb.append(ALPHABET_BASE32.charAt((tampon >> (bits - 5)) & 31));
                bits -= 5;
            }
        }
        if (bits > 0) {
            sb.append(ALPHABET_BASE32.charAt((tampon << (5 - bits)) & 31));
        }
        return sb.toString();
    }

    static byte[] decoderBase32(String texte) {
        String propre = texte.replace("=", "").replace(" ", "").toUpperCase();
        ByteBuffer sortie = ByteBuffer.allocate(propre.length() * 5 / 8);
        int tampon = 0;
        int bits = 0;
        for (char ch : propre.toCharArray()) {
            int valeur = ALPHABET_BASE32.indexOf(ch);
            if (valeur < 0) {
                throw new IllegalArgumentException("Caractere Base32 invalide");
            }
            tampon = (tampon << 5) | valeur;
            bits += 5;
            if (bits >= 8) {
                sortie.put((byte) (tampon >> (bits - 8)));
                bits -= 8;
            }
        }
        return sortie.array();
    }

    private static String encoder(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
