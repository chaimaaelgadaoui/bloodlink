package com.bloodlink.request.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.security.interfaces.RSAPublicKey;

/**
 * Lit l'utilisateur connecté depuis le header "Authorization: Bearer <JWT>".
 * [RS256] Vérification avec la clé PUBLIQUE (JWT_CLE_PUBLIQUE) : algorithme RS256 uniquement,
 * kid de cette clé, émetteur (iss) et expiration obligatoires. Ce service ne peut pas fabriquer de jeton.
 */
@Component
public class IdentiteResolver {

    static final String ALGORITHME = "RS256";
    private static final String TOKEN_INVALIDE = "Token invalide ou expiré";

    private final JwtParser parser;
    private final String kidAttendu;

    public IdentiteResolver(@Value("${jwt.cle-publique:}") String clePubliqueBase64,
                            @Value("${jwt.emetteur:bloodlink-auth}") String emetteur) {
        RSAPublicKey clePublique = ClesRsa.lirePublique(clePubliqueBase64, "JWT_CLE_PUBLIQUE");
        this.kidAttendu = ClesRsa.kid(clePublique);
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

    public record Utilisateur(Long id, String role, String email) {}
}
