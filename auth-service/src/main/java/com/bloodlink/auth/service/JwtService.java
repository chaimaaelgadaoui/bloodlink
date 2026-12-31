package com.bloodlink.auth.service;

import com.bloodlink.auth.entity.Utilisateur;
import io.jsonwebtoken.Jwts;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Genere les tokens JWT apres un login reussi, signes en RS256 (cle asymetrique).
 * Seul l'auth-service possede la cle PRIVEE (JWT_CLE_PRIVEE, infra/.env) : la gateway et le
 * request-service n'ont que la cle PUBLIQUE, qui permet de verifier un jeton mais pas d'en fabriquer.
 * Chaque jeton porte le kid de la cle et l'emetteur (iss), verifies par les services.
 * La cle publique est aussi publiee au format JWKS (RFC 7517), comme le fait un fournisseur OIDC.
 */
@Service
public class JwtService {

    public static final String EMETTEUR_PAR_DEFAUT = "bloodlink-auth";

    private final RSAPrivateCrtKey clePrivee;
    private final RSAPublicKey clePublique;
    private final String kid;
    private final String emetteur;
    private final long expirationMs;

    public JwtService(@Value("${jwt.cle-privee:}") String clePriveeBase64,
                      @Value("${jwt.emetteur:" + EMETTEUR_PAR_DEFAUT + "}") String emetteur,
                      @Value("${jwt.expiration-ms}") long expirationMs) {
        this.clePrivee = ClesRsa.lirePrivee(clePriveeBase64, "JWT_CLE_PRIVEE");
        this.clePublique = ClesRsa.publiqueDe(clePrivee);
        this.kid = ClesRsa.kid(clePublique);
        this.emetteur = emetteur;
        this.expirationMs = expirationMs;
    }

    public String generateToken(Utilisateur utilisateur) {
        Date maintenant = new Date();
        Date expiration = new Date(maintenant.getTime() + expirationMs);

        return Jwts.builder()
                .header().keyId(kid).and()
                .issuer(emetteur)
                .subject(String.valueOf(utilisateur.getId()))
                .claim("email", utilisateur.getEmail())
                .claim("role", utilisateur.getRole().name())
                .issuedAt(maintenant)
                .expiration(expiration)
                .signWith(clePrivee, Jwts.SIG.RS256)
                .compact();
    }

    /** Jeu de cles publiques (JWKS) : uniquement la partie publique, jamais la cle privee. */
    public Map<String, Object> jwks() {
        Map<String, Object> jwk = new LinkedHashMap<>();
        jwk.put("kty", "RSA");
        jwk.put("use", "sig");
        jwk.put("alg", "RS256");
        jwk.put("kid", kid);
        jwk.put("n", ClesRsa.base64Url(clePublique.getModulus()));
        jwk.put("e", ClesRsa.base64Url(clePublique.getPublicExponent()));
        return Map.of("keys", List.of(jwk));
    }

    public String getKid() {
        return kid;
    }

    public RSAPublicKey getClePublique() {
        return clePublique;
    }

    public long getExpirationMs() {
        return expirationMs;
    }
}
