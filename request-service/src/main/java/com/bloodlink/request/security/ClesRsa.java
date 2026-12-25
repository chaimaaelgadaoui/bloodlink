package com.bloodlink.request.security;

import io.jsonwebtoken.security.Jwks;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * [RS256] Cle PUBLIQUE RSA qui verifie les jetons (le request-service ne peut pas en fabriquer).
 * Format : DER X.509 en Base64, en-tetes PEM toleres. kid = empreinte RFC 7638 (JJWT), comme l'auth-service.
 */
public final class ClesRsa {

    public static final int TAILLE_MINIMALE_BITS = 2048;

    private ClesRsa() {
    }

    public static RSAPublicKey lirePublique(String base64, String nomVariable) {
        if (base64 == null || base64.isBlank()) {
            throw new IllegalStateException(nomVariable + " manquante : la copier depuis infra/.env (voir README)");
        }
        RSAPublicKey cle;
        try {
            byte[] der = Base64.getDecoder().decode(base64.replaceAll("-----(BEGIN|END)[A-Z ]+-----", "").replaceAll("\\s", ""));
            cle = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (IllegalArgumentException | ClassCastException | GeneralSecurityException e) {
            throw new IllegalStateException(nomVariable + " n'est pas une cle publique RSA valide (X.509, Base64)", e);
        }
        if (cle.getModulus().bitLength() < TAILLE_MINIMALE_BITS) {
            throw new IllegalStateException(nomVariable + " : cle RSA trop courte (minimum " + TAILLE_MINIMALE_BITS + " bits)");
        }
        return cle;
    }

    /** kid attendu dans l'en-tete des jetons : empreinte RFC 7638 de la cle publique. */
    public static String kid(RSAPublicKey cle) {
        return Jwks.builder().key(cle).idFromThumbprint().build().getId();
    }
}
