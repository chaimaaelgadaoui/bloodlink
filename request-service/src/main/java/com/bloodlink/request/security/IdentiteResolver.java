package com.bloodlink.request.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Jwks;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.Optional;

/**
 * Lit l'utilisateur connecté depuis le header "Authorization: Bearer <JWT>".
 * [RS256] Vérification avec la clé PUBLIQUE (JWT_CLE_PUBLIQUE) : algorithme RS256 uniquement,
 * kid de cette clé, émetteur (iss) et expiration obligatoires. Ce service ne peut pas fabriquer de jeton.
 */
@Component
public class IdentiteResolver {

    static final String ALGORITHME = "RS256";
    static final int TAILLE_MINIMALE_BITS = 2048;
    private static final String TOKEN_INVALIDE = "Token invalide ou expiré";

    private final JwtParser parser;
    private final String kidAttendu;

    public IdentiteResolver(@Value("${jwt.cle-publique:}") String clePubliqueBase64,
                            @Value("${jwt.emetteur:bloodlink-auth}") String emetteur) {
        RSAPublicKey clePublique = lireClePublique(clePubliqueBase64);
        this.kidAttendu = kid(clePublique);
        this.parser = Jwts.parser().verifyWith(clePublique).requireIssuer(emetteur).build();
    }

    public Utilisateur depuis(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token manquant");
        }
        try {
            Jws<Claims> jws = parser.parseSignedClaims(authorization.substring(7).trim());
            Claims claims = jws.getPayload();
            if (!ALGORITHME.equals(jws.getHeader().getAlgorithm()) || !kidAttendu.equals(jws.getHeader().getKeyId())
                    || claims.getExpiration() == null || claims.get("role") == null) {
                throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, TOKEN_INVALIDE);
            }
            return new Utilisateur(Long.valueOf(claims.getSubject()),
                    String.valueOf(claims.get("role")), (String) claims.get("email"));
        } catch (JwtException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, TOKEN_INVALIDE);
        }
    }

    public Utilisateur exiger(String authorization, String role) {
        Utilisateur u = depuis(authorization);
        if (!role.equals(u.role())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Accès réservé au rôle " + role);
        }
        return u;
    }

    /** JWT_CLE_PUBLIQUE : DER X.509 en Base64 (en-tetes PEM et retours a la ligne toleres), RSA 2048 bits minimum. */
    static RSAPublicKey lireClePublique(String valeur) {
        String base64 = Optional.ofNullable(valeur)
                .map(v -> v.replaceAll("-----(BEGIN|END)[A-Z ]+-----", "").replaceAll("\\s", ""))
                .filter(v -> !v.isEmpty())
                .orElseThrow(() -> new IllegalStateException("JWT_CLE_PUBLIQUE manquante : la copier depuis infra/.env (voir README)"));
        PublicKey cle;
        try {
            cle = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (IllegalArgumentException | GeneralSecurityException e) {
            throw new IllegalStateException("JWT_CLE_PUBLIQUE n'est pas une cle publique RSA valide (X.509, Base64)", e);
        }
        if (cle instanceof RSAPublicKey rsa && rsa.getModulus().bitLength() >= TAILLE_MINIMALE_BITS) {
            return rsa;
        }
        throw new IllegalStateException("JWT_CLE_PUBLIQUE : cle RSA trop courte (minimum " + TAILLE_MINIMALE_BITS + " bits)");
    }

    /** kid attendu : empreinte RFC 7638 de la cle publique (la meme que celle calculee par l'auth-service). */
    static String kid(RSAPublicKey cle) {
        return Jwks.builder().key(cle).idFromThumbprint().build().getId();
    }

    public record Utilisateur(Long id, String role, String email) {}
}
