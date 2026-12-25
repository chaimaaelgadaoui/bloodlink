package com.bloodlink.auth.service;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * Lecture des cles RSA des jetons (RS256) depuis les variables d'environnement.
 * Format : DER encode en Base64 (PKCS#8 pour la cle privee). Les en-tetes PEM et les retours
 * a la ligne sont toleres. Le kid est l'empreinte RFC 7638 de la cle publique : il change
 * automatiquement quand on change de cle, sans variable de plus a gerer.
 */
public final class ClesRsa {

    /** En dessous, RS256 n'est plus considere comme sur (et JJWT refuse la cle). */
    public static final int TAILLE_MINIMALE_BITS = 2048;

    private ClesRsa() {
    }

    /** Cle privee RSA (PKCS#8, Base64). Message clair si la variable est absente ou invalide. */
    public static RSAPrivateCrtKey lirePrivee(String base64, String nomVariable) {
        byte[] der = decoder(base64, nomVariable);
        PrivateKey cle;
        try {
            cle = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(nomVariable + " n'est pas une cle privee RSA PKCS#8 valide", e);
        } finally {
            Arrays.fill(der, (byte) 0);
        }
        if (!(cle instanceof RSAPrivateCrtKey crt)) {
            throw new IllegalStateException(nomVariable + " doit etre une cle privee RSA complete (format CRT)");
        }
        verifierTaille(crt.getModulus(), nomVariable);
        return crt;
    }

    /** Cle publique correspondant a la cle privee (meme modulus, meme exposant public). */
    public static RSAPublicKey publiqueDe(RSAPrivateCrtKey privee) {
        try {
            return (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new RSAPublicKeySpec(privee.getModulus(), privee.getPublicExponent()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cle publique impossible a calculer", e);
        }
    }

    /** kid = empreinte JWK RFC 7638 (SHA-256, Base64url sans padding). */
    public static String kid(RSAPublicKey cle) {
        String json = "{\"e\":\"" + base64Url(cle.getPublicExponent()) + "\",\"kty\":\"RSA\",\"n\":\""
                + base64Url(cle.getModulus()) + "\"}";
        try {
            byte[] empreinte = MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(empreinte);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Entier non signe, big-endian, en Base64url sans padding (format JWK, RFC 7518). */
    public static String base64Url(BigInteger valeur) {
        byte[] octets = valeur.toByteArray();
        if (octets.length > 1 && octets[0] == 0) {
            octets = Arrays.copyOfRange(octets, 1, octets.length);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    static byte[] decoder(String base64, String nomVariable) {
        if (base64 == null || base64.isBlank()) {
            throw new IllegalStateException(nomVariable + " manquante : la generer avec "
                    + "'java infra/GenererClesJwt.java infra/.env' (voir README)");
        }
        String nettoye = base64.replaceAll("-----(BEGIN|END)[A-Z ]+-----", "").replaceAll("\\s", "");
        try {
            return Base64.getDecoder().decode(nettoye);
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException(nomVariable + " n'est pas du Base64 valide", e);
        }
    }

    static void verifierTaille(BigInteger modulus, String nomVariable) {
        if (modulus.bitLength() < TAILLE_MINIMALE_BITS) {
            throw new IllegalStateException(nomVariable + " : cle RSA trop courte (" + modulus.bitLength()
                    + " bits, minimum " + TAILLE_MINIMALE_BITS + ")");
        }
    }
}
