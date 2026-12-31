package com.bloodlink.request.security;

import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;

/**
 * [RS256] Cles et jetons de test, generes a chaque lancement : aucun secret ecrit dans le code.
 * Les jetons ont la meme forme que ceux de l'auth-service (RS256, kid, iss, exp).
 */
public final class FabriqueJetons {

    public static final String EMETTEUR = "bloodlink-auth";
    public static final KeyPair CLES = nouvellesCles();

    private FabriqueJetons() {
    }

    public static KeyPair nouvellesCles() {
        try {
            KeyPairGenerator generateur = KeyPairGenerator.getInstance("RSA");
            generateur.initialize(2048);
            return generateur.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Valeur de JWT_CLE_PUBLIQUE pour les tests (X.509 DER en Base64). */
    public static String clePubliqueBase64() {
        return Base64.getEncoder().encodeToString(CLES.getPublic().getEncoded());
    }

    /** kid RFC 7638, calcule ici independamment du code teste. */
    public static String kid(RSAPublicKey cle) {
        String json = "{\"e\":\"" + b64u(cle.getPublicExponent()) + "\",\"kty\":\"RSA\",\"n\":\"" + b64u(cle.getModulus()) + "\"}";
        try {
            return Base64.getUrlEncoder().withoutPadding().encodeToString(
                    MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String b64u(BigInteger valeur) {
        byte[] octets = valeur.toByteArray();
        if (octets[0] == 0) {
            octets = Arrays.copyOfRange(octets, 1, octets.length);
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(octets);
    }

    /** Debut d'un jeton valide (comme l'auth-service), a completer ou modifier dans un test. */
    public static JwtBuilder base(String userId, String role) {
        return Jwts.builder()
                .header().keyId(kid((RSAPublicKey) CLES.getPublic())).and()
                .issuer(EMETTEUR)
                .subject(userId)
                .claim("role", role)
                .claim("email", "test" + userId + "@bloodlink.ma")
                .issuedAt(new Date())
                .expiration(Date.from(Instant.now().plusSeconds(300)));
    }

    /** Jeton valide, signe RS256 avec la cle privee de test. */
    public static String jeton(String userId, String role) {
        return base(userId, role).signWith(CLES.getPrivate(), Jwts.SIG.RS256).compact();
    }
}
