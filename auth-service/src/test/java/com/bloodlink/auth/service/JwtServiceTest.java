package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Jwks;
import java.lang.reflect.Field;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** [RS256] Jetons signes avec la cle PRIVEE, verifiables avec la seule cle PUBLIQUE (publiee en JWKS). */
class JwtServiceTest {

    private static final KeyPair CLES = cles(2048);
    private static final String CLE_PRIVEE = Base64.getEncoder().encodeToString(CLES.getPrivate().getEncoded());

    private final JwtService service = new JwtService(CLE_PRIVEE, JwtService.EMETTEUR_PAR_DEFAUT, 3_600_000);

    private static KeyPair cles(int bits) {
        try {
            KeyPairGenerator generateur = KeyPairGenerator.getInstance("RSA");
            generateur.initialize(bits);
            return generateur.generateKeyPair();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static Utilisateur utilisateur() throws Exception {
        Utilisateur u = new Utilisateur();
        Field id = Utilisateur.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(u, 17L);
        u.setEmail("admin@bloodlink.ma");
        u.setRole(Role.ADMIN);
        return u;
    }

    @Test
    void jetonSigneRs256AvecKidEtEmetteur() throws Exception {
        String jeton = service.generateToken(utilisateur());

        // Verification avec la cle PUBLIQUE seulement (comme la gateway)
        Jws<Claims> jws = Jwts.parser().verifyWith(CLES.getPublic()).requireIssuer("bloodlink-auth").build()
                .parseSignedClaims(jeton);
        assertThat(jws.getHeader().getAlgorithm()).isEqualTo("RS256");
        assertThat(jws.getHeader().getKeyId()).isEqualTo(service.getKid());
        assertThat(jws.getPayload().getSubject()).isEqualTo("17");
        assertThat(jws.getPayload().get("role", String.class)).isEqualTo("ADMIN");
        assertThat(jws.getPayload().get("email", String.class)).isEqualTo("admin@bloodlink.ma");
        long duree = jws.getPayload().getExpiration().getTime() - jws.getPayload().getIssuedAt().getTime();
        assertThat(duree).isEqualTo(3_600_000L);
    }

    @Test
    void clePubliqueDeduiteDeLaClePrivee() {
        assertThat(service.getClePublique().getEncoded()).isEqualTo(CLES.getPublic().getEncoded());
    }

    @Test
    void kidEstLEmpreinteRfc7638() {
        // Calcul independant par JJWT : meme kid
        String kidJjwt = Jwks.builder().key((RSAPublicKey) CLES.getPublic()).idFromThumbprint().build().getId();
        assertThat(service.getKid()).isEqualTo(kidJjwt);
    }

    @Test
    @SuppressWarnings("unchecked")
    void jwksNeContientQueLaPartiePublique() {
        Map<String, Object> jwks = service.jwks();
        List<Map<String, Object>> keys = (List<Map<String, Object>>) jwks.get("keys");
        assertThat(keys).hasSize(1);
        Map<String, Object> jwk = keys.get(0);
        assertThat(jwk).containsOnlyKeys("kty", "use", "alg", "kid", "n", "e");
        assertThat(jwk).containsEntry("kty", "RSA").containsEntry("alg", "RS256").containsEntry("use", "sig")
                .containsEntry("kid", service.getKid()).containsEntry("e", "AQAB");
        RSAPublicKey publique = (RSAPublicKey) CLES.getPublic();
        assertThat(new BigInteger(1, Base64.getUrlDecoder().decode((String) jwk.get("n")))).isEqualTo(publique.getModulus());
    }

    @Test
    void uneAutreCleNeVerifiePasLeJeton() throws Exception {
        String jeton = service.generateToken(utilisateur());
        assertThatThrownBy(() -> Jwts.parser().verifyWith(cles(2048).getPublic()).build().parseSignedClaims(jeton))
                .isInstanceOf(io.jsonwebtoken.JwtException.class);
    }

    @Test
    void clePriveeManquanteEmpecheLeDemarrage() {
        assertThatThrownBy(() -> new JwtService("", "bloodlink-auth", 1000))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_CLE_PRIVEE");
    }

    @Test
    void clePriveeInvalideRefusee() {
        assertThatThrownBy(() -> new JwtService("pas une cle", "bloodlink-auth", 1000))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_CLE_PRIVEE");
        String publiqueAuLieuDePrivee = Base64.getEncoder().encodeToString(CLES.getPublic().getEncoded());
        assertThatThrownBy(() -> new JwtService(publiqueAuLieuDePrivee, "bloodlink-auth", 1000))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("PKCS#8");
    }

    @Test
    void cleTropCourteRefusee() {
        String courte = Base64.getEncoder().encodeToString(cles(1024).getPrivate().getEncoded());
        assertThatThrownBy(() -> new JwtService(courte, "bloodlink-auth", 1000))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("trop courte");
    }

    @Test
    void formatPemAccepte() {
        // En-tetes PEM ecrits en deux morceaux : la cle est generee au lancement du test (ce n'est la cle de personne),
        // et la detection de secrets (gitleaks) ne doit pas la prendre pour une vraie cle commitee.
        String entete = "PRIVATE " + "KEY";
        String pem = "-----BEGIN " + entete + "-----\n" + CLE_PRIVEE.replaceAll("(.{64})", "$1\n") + "\n-----END " + entete + "-----\n";
        assertThat(new JwtService(pem, "bloodlink-auth", 1000).getKid()).isEqualTo(service.getKid());
    }
}
