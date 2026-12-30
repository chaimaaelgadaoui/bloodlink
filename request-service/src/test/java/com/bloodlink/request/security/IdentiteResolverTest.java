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

    private final IdentiteResolver resolver = new IdentiteResolver(FabriqueJetons.clePubliqueBase64(), FabriqueJetons.EMETTEUR);

    private void assertStatut(String jeton, HttpStatus attendu) {
        assertThatThrownBy(() -> resolver.depuis("Bearer " + jeton))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> assertThat(e.getStatusCode()).isEqualTo(attendu));
    }

    @Test
    void jetonValideDonneLUtilisateur() {
        IdentiteResolver.Utilisateur u = resolver.depuis("Bearer " + FabriqueJetons.jeton("5", "CENTRE"));
        assertThat(u.id()).isEqualTo(5L);
        assertThat(u.role()).isEqualTo("CENTRE");
        assertThat(u.email()).isEqualTo("test5@bloodlink.ma");
    }

    @Test
    void autreAlgorithmeRsaRefuse() {
        assertStatut(FabriqueJetons.base("5", "CENTRE").signWith(FabriqueJetons.CLES.getPrivate(), Jwts.SIG.RS512).compact(),
                HttpStatus.UNAUTHORIZED);
    }

    @Test
    void mauvaisKidRefuse() {
        assertStatut(FabriqueJetons.base("5", "CENTRE").header().keyId("autre").and()
                .signWith(FabriqueJetons.CLES.getPrivate(), Jwts.SIG.RS256).compact(), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void mauvaisEmetteurRefuse() {
        assertStatut(FabriqueJetons.base("5", "CENTRE").issuer("pirate")
                .signWith(FabriqueJetons.CLES.getPrivate(), Jwts.SIG.RS256).compact(), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void sansExpirationRefuse() {
        assertStatut(FabriqueJetons.base("5", "CENTRE").expiration(null)
                .signWith(FabriqueJetons.CLES.getPrivate(), Jwts.SIG.RS256).compact(), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void jetonExpireRefuse() {
        assertStatut(FabriqueJetons.base("5", "CENTRE").expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(FabriqueJetons.CLES.getPrivate(), Jwts.SIG.RS256).compact(), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void sansRoleRefuse() {
        assertStatut(Jwts.builder().header().keyId(FabriqueJetons.kid((RSAPublicKey) FabriqueJetons.CLES.getPublic())).and()
                .issuer(FabriqueJetons.EMETTEUR).subject("5").expiration(Date.from(Instant.now().plusSeconds(300)))
                .signWith(FabriqueJetons.CLES.getPrivate(), Jwts.SIG.RS256).compact(), HttpStatus.UNAUTHORIZED);
    }

    @Test
    void mauvaisRoleDonne403() {
        assertThatThrownBy(() -> resolver.exiger("Bearer " + FabriqueJetons.jeton("5", "DONNEUR"), "CENTRE"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void cleInvalideOuTropCourteRefusee() throws Exception {
        assertThatThrownBy(() -> new IdentiteResolver("pas-une-cle!", FabriqueJetons.EMETTEUR))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_CLE_PUBLIQUE");
        java.security.KeyPairGenerator generateur = java.security.KeyPairGenerator.getInstance("RSA");
        generateur.initialize(1024);
        String courte = java.util.Base64.getEncoder().encodeToString(generateur.generateKeyPair().getPublic().getEncoded());
        assertThatThrownBy(() -> new IdentiteResolver(courte, FabriqueJetons.EMETTEUR))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("trop courte");
    }

    @Test
    void formatPemAccepte_etKidConformeRfc7638() {
        String pem = "-----BEGIN PUBLIC KEY-----\n" + FabriqueJetons.clePubliqueBase64().replaceAll("(.{64})", "$1\n")
                + "\n-----END PUBLIC KEY-----\n";
        IdentiteResolver avecPem = new IdentiteResolver(pem, FabriqueJetons.EMETTEUR);
        assertThat(avecPem.depuis("Bearer " + FabriqueJetons.jeton("8", "CENTRE")).id()).isEqualTo(8L);
        RSAPublicKey cle = (RSAPublicKey) FabriqueJetons.CLES.getPublic();
        assertThat(IdentiteResolver.kid(cle)).isEqualTo(FabriqueJetons.kid(cle));
    }

    @Test
    void cleManquanteEmpecheLeDemarrage() {
        assertThatThrownBy(() -> new IdentiteResolver(" ", FabriqueJetons.EMETTEUR))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_CLE_PUBLIQUE");
    }
}
