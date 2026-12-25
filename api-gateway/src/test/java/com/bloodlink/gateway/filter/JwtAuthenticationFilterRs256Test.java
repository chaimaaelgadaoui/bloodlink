package com.bloodlink.gateway.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bloodlink.gateway.JetonsDeTest;
import io.jsonwebtoken.Jwts;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.SecretKey;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * [RS256] La gateway n'accepte que les jetons signes par la cle PRIVEE de l'auth-service :
 * algorithme RS256, bon kid, bon emetteur, expiration presente et non depassee.
 * Tout le reste (HS256, "none", autre cle, RS512...) recoit 401 et n'atteint jamais le service.
 */
class JwtAuthenticationFilterRs256Test {

    private final JwtAuthenticationFilter filtre =
            new JwtAuthenticationFilter(JetonsDeTest.clePubliqueBase64(), JetonsDeTest.EMETTEUR);
    private final AtomicReference<ServerWebExchange> transmis = new AtomicReference<>();
    private final GatewayFilterChain chaine = exchange -> {
        transmis.set(exchange);
        return Mono.empty();
    };

    private MockServerWebExchange appeler(String jeton) {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/donors/moi").header("Authorization", "Bearer " + jeton).build());
        filtre.filter(exchange, chaine).block();
        return exchange;
    }

    private void assertRefuse(String jeton) {
        MockServerWebExchange exchange = appeler(jeton);
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(transmis.get()).as("la requete ne doit pas atteindre le service").isNull();
    }

    @Test
    void jetonRs256ValideTransmetLIdentite() {
        appeler(JetonsDeTest.jeton("42", "DONNEUR"));

        assertThat(transmis.get()).isNotNull();
        assertThat(transmis.get().getRequest().getHeaders().getFirst(JwtAuthenticationFilter.HEADER_USER_ID)).isEqualTo("42");
        assertThat(transmis.get().getRequest().getHeaders().getFirst(JwtAuthenticationFilter.HEADER_USER_ROLE)).isEqualTo("DONNEUR");
        assertThat(transmis.get().getRequest().getHeaders().getFirst(JwtAuthenticationFilter.HEADER_USER_EMAIL))
                .isEqualTo("test42@bloodlink.ma");
    }

    @Test
    void ancienJetonHs256Refuse() {
        // Ancien format (cle partagee) : refuse, meme s'il est bien forme
        SecretKey ancienneCle = Jwts.SIG.HS256.key().build();
        assertRefuse(Jwts.builder().subject("42").claim("role", "ADMIN").issuer(JetonsDeTest.EMETTEUR)
                .expiration(Date.from(Instant.now().plusSeconds(300))).signWith(ancienneCle).compact());
    }

    @Test
    void attaqueConfusionAlgorithmeRefusee() {
        // Attaque classique : signer en HS256 avec la cle PUBLIQUE (connue de tous) comme secret HMAC
        SecretKey clePubliqueCommeSecret = io.jsonwebtoken.security.Keys.hmacShaKeyFor(
                JetonsDeTest.CLES.getPublic().getEncoded());
        assertRefuse(JetonsDeTest.base("1", "ADMIN").signWith(clePubliqueCommeSecret, Jwts.SIG.HS256).compact());
    }

    @Test
    void jetonNonSigneRefuse() {
        // alg "none" : aucune signature
        assertRefuse(JetonsDeTest.base("1", "ADMIN").compact());
    }

    @Test
    void jetonSigneParUneAutreCleRefuse() {
        KeyPair autre = JetonsDeTest.nouvellesCles();
        assertRefuse(Jwts.builder().header().keyId(JetonsDeTest.kid((RSAPublicKey) JetonsDeTest.CLES.getPublic())).and()
                .issuer(JetonsDeTest.EMETTEUR).subject("1").claim("role", "ADMIN")
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(autre.getPrivate(), Jwts.SIG.RS256).compact());
    }

    @Test
    void autreAlgorithmeRsaRefuse() {
        // Meme cle, mais RS512 : seul RS256 est accepte
        assertRefuse(JetonsDeTest.base("1", "ADMIN").signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS512).compact());
    }

    @Test
    void mauvaisKidRefuse() {
        assertRefuse(JetonsDeTest.base("1", "ADMIN").header().keyId("ancienne-cle").and()
                .signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS256).compact());
    }

    @Test
    void sansKidRefuse() {
        assertRefuse(Jwts.builder().issuer(JetonsDeTest.EMETTEUR).subject("1").claim("role", "ADMIN")
                .expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS256).compact());
    }

    @Test
    void mauvaisEmetteurRefuse() {
        assertRefuse(JetonsDeTest.base("1", "ADMIN").issuer("pirate")
                .signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS256).compact());
    }

    @Test
    void sansExpirationRefuse() {
        assertRefuse(JetonsDeTest.base("1", "ADMIN").expiration(null)
                .signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS256).compact());
    }

    @Test
    void jetonExpireRefuse() {
        assertRefuse(JetonsDeTest.base("1", "ADMIN").expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS256).compact());
    }

    @Test
    void signatureModifieeRefusee() {
        String jeton = JetonsDeTest.jeton("1", "DONNEUR");
        char dernier = jeton.charAt(jeton.length() - 2);
        assertRefuse(jeton.substring(0, jeton.length() - 2) + (dernier == 'A' ? 'B' : 'A') + jeton.charAt(jeton.length() - 1));
    }

    @Test
    void cleManquanteOuInvalideEmpecheLeDemarrage() {
        assertThatThrownBy(() -> new JwtAuthenticationFilter("", JetonsDeTest.EMETTEUR))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_CLE_PUBLIQUE");
        assertThatThrownBy(() -> new JwtAuthenticationFilter("pas-une-cle!", JetonsDeTest.EMETTEUR))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cleTropCourteRefusee() throws Exception {
        KeyPairGenerator generateur = KeyPairGenerator.getInstance("RSA");
        generateur.initialize(1024);
        String courte = Base64.getEncoder().encodeToString(generateur.generateKeyPair().getPublic().getEncoded());
        assertThatThrownBy(() -> new JwtAuthenticationFilter(courte, JetonsDeTest.EMETTEUR))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("trop courte");
    }

    @Test
    void formatPemAccepte() {
        String pem = "-----BEGIN PUBLIC KEY-----\n" + JetonsDeTest.clePubliqueBase64().replaceAll("(.{64})", "$1\n")
                + "\n-----END PUBLIC KEY-----\n";
        JwtAuthenticationFilter avecPem = new JwtAuthenticationFilter(pem, JetonsDeTest.EMETTEUR);
        MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/donors/moi")
                .header("Authorization", "Bearer " + JetonsDeTest.jeton("7", "DONNEUR")).build());
        avecPem.filter(exchange, chaine).block();
        assertThat(transmis.get()).isNotNull();
    }

    @Test
    void kidCalculeCommeRfc7638() {
        RSAPublicKey cle = (RSAPublicKey) JetonsDeTest.CLES.getPublic();
        assertThat(ClesRsa.kid(cle)).isEqualTo(JetonsDeTest.kid(cle)).hasSize(43);
    }
}
