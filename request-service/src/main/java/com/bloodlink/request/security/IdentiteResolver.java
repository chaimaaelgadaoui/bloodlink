package com.bloodlink.request.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.SecretKey;

/** Lit l'utilisateur connecté depuis le header "Authorization: Bearer <JWT>". */
@Component
public class IdentiteResolver {

    private final SecretKey key;

    public IdentiteResolver(@Value("${jwt.secret}") String secret) {
        this.key = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secret));
    }

    public Utilisateur depuis(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token manquant");
        }
        try {
            Claims claims = Jwts.parser().verifyWith(key).build()
                    .parseSignedClaims(authorization.substring(7)).getPayload();
            return new Utilisateur(Long.valueOf(claims.getSubject()),
                    String.valueOf(claims.get("role")), (String) claims.get("email"));
        } catch (JwtException | IllegalArgumentException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Token invalide ou expiré");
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