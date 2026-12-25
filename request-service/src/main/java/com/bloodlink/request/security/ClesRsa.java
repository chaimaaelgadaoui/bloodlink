package com.bloodlink.request.security;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * Lecture de la cle PUBLIQUE RSA qui verifie les jetons (RS256) [cle publique seulement :
 * le request-service ne peut pas fabriquer de jeton]. Format : DER X.509 (SubjectPublicKeyInfo) en Base64,
 * en-tetes PEM toleres. Le kid attendu est l'empreinte RFC 7638 de cette cle.
 */
public final class ClesRsa {

    public static final int TAILLE_MINIMALE_BITS = 2048;

    private ClesRsa() {
    }

    public static RSAPublicKey lirePublique(String base64, String nomVariable) {
        if (base64 == null || base64.isBlank()) {
            throw new IllegalStateException(nomVariable + " manquante : la copier depuis infra/.env (voir README)");
        }
        String nettoye = base64.replaceAll("-----(BEGIN|END)[A-Z ]+-----", "").replaceAll("\\s", "");
        PublicKey cle;
        try {
            cle = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(nettoye)));
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new IllegalStateException(nomVariable + " n'est pas une cle publique RSA valide (X.509, Base64)", e);
        }
        RSAPublicKey rsa = (RSAPublicKey) cle;
        if (rsa.getModulus().bitLength() < TAILLE_MINIMALE_BITS) {
            throw new IllegalStateException(nomVariable + " : cle RSA trop courte (" + rsa.getModulus().bitLength()
                    + " bits, minimum " + TAILLE_MINIMALE_BITS + ")");
        }
        return rsa;
    }

    /** kid = empreinte JWK RFC 7638 (SHA-256, Base64url sans padding), identique a celle de l'auth-service. */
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

    static String base64Url(BigInteger valeur) {
        byte[] octets = valeur.toByteArray();
        if (octets.length > 1 && octets[0] == 0) {
            octets = Arrays.copyOfRange(octets, 1, octets.length);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }
}
