package com.bloodlink.request.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.jsonwebtoken.Jwts;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** [RS256] Le request-service verifie lui aussi les jetons avec la cle PUBLIQUE uniquement. */
class IdentiteResolverTest {

    private final IdentiteResolver resolver = new IdentiteResolver(JetonsDeTest.clePubliqueBase64(), JetonsDeTest.EMETTEUR);

    private void assertStatut(String jeton, HttpStatus attendu) {
        assertThatThrownBy(() -> resolver.depuis("Bearer " + jeton))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(attendu));
    }

    @Test
    void jetonValideDonneLUtilisateur() {
        IdentiteResolver.Utilisateur u = resolver.depuis("Bearer " + JetonsDeTest.jeton("5", "CENTRE"));
        assertThat(u.id()).isEqualTo(5L);
        assertThat(u.role()).isEqualTo("CENTRE");
        assertThat(u.email()).isEqualTo("test5@bloodlink.ma");
    }

    @Test
    void autreAlgorithmeRsaRefuse() {
        assertStatut(JetonsDeTest.base("5", "CENTRE").signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS512).compact(),
                HttpStatus.UNAUTHORIZED);
    }

    @Test
    void mauvaisKidRefuse() {
        assertStatut(JetonsDeTest.base("5", "CENTRE").header().keyId("autre").and()
                .signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS256).compact(), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void mauvaisEmetteurRefuse() {
        assertStatut(JetonsDeTest.base("5", "CENTRE").issuer("pirate")
                .signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS256).compact(), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void sansExpirationRefuse() {
        assertStatut(JetonsDeTest.base("5", "CENTRE").expiration(null)
                .signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS256).compact(), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void jetonExpireRefuse() {
        assertStatut(JetonsDeTest.base("5", "CENTRE").expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS256).compact(), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void sansRoleRefuse() {
        assertStatut(Jwts.builder().header().keyId(JetonsDeTest.kid((RSAPublicKey) JetonsDeTest.CLES.getPublic())).and()
                .issuer(JetonsDeTest.EMETTEUR).subject("5").expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(JetonsDeTest.CLES.getPrivate(), Jwts.SIG.RS256).compact(), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void mauvaisRoleDonne403() {
        assertThatThrownBy(() -> resolver.exiger("Bearer " + JetonsDeTest.jeton("5", "DONNEUR"), "CENTRE"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void cleManquanteEmpecheLeDemarrage() {
        assertThatThrownBy(() -> new IdentiteResolver(" ", JetonsDeTest.EMETTEUR))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_CLE_PUBLIQUE");
    }
}
