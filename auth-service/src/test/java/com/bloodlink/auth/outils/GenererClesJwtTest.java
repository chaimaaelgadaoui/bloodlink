package com.bloodlink.auth.outils;

import static org.assertj.core.api.Assertions.assertThat;

import io.jsonwebtoken.security.Jwks;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** [RS256] Generateur de cles : ecrit les cles sans les afficher, n'ecrase rien sans --remplacer, garde la cle TOTP. */
class GenererClesJwtTest {

    @TempDir
    Path dossier;

    private Path env(String contenu) throws Exception {
        Path f = dossier.resolve(".env");
        Files.writeString(f, contenu, StandardCharsets.UTF_8);
        return f;
    }

    private static String valeur(Path f, String nom) throws Exception {
        return GenererClesJwt.valeur(Files.readAllLines(f), nom);
    }

    @Test
    void ecritUnePaireDeClesValideEtCreeLaCleTotp() throws Exception {
        Path f = env("POSTGRES_PASSWORD=x\nJWT_CLE_PRIVEE=\nJWT_CLE_PUBLIQUE=\nTOTP_CLE_CHIFFREMENT=\n");

        List<String> faits = GenererClesJwt.executer(f, false);

        KeyFactory kf = KeyFactory.getInstance("RSA");
        RSAPrivateCrtKey privee = (RSAPrivateCrtKey) kf.generatePrivate(
                new PKCS8EncodedKeySpec(Base64.getDecoder().decode(valeur(f, "JWT_CLE_PRIVEE"))));
        RSAPublicKey publique = (RSAPublicKey) kf.generatePublic(
                new X509EncodedKeySpec(Base64.getDecoder().decode(valeur(f, "JWT_CLE_PUBLIQUE"))));
        assertThat(publique.getModulus()).isEqualTo(privee.getModulus());
        assertThat(publique.getModulus().bitLength()).isEqualTo(GenererClesJwt.TAILLE_RSA);
        assertThat(Base64.getDecoder().decode(valeur(f, "TOTP_CLE_CHIFFREMENT"))).hasSize(32);
        assertThat(valeur(f, "POSTGRES_PASSWORD")).isEqualTo("x");
        // le kid affiche est bien celui de la cle publique, et aucune cle n'apparait dans le resume
        String kid = Jwks.builder().key(publique).idFromThumbprint().build().getId();
        assertThat(String.join("\n", faits)).contains(kid)
                .doesNotContain(valeur(f, "JWT_CLE_PRIVEE"), valeur(f, "JWT_CLE_PUBLIQUE"), valeur(f, "TOTP_CLE_CHIFFREMENT"));
        assertThat(dossier.resolve(".env.tmp")).doesNotExist();
    }

    @Test
    void neRemplacePasDesClesExistantesSansRemplacer_niJamaisLaCleTotp() throws Exception {
        Path f = env("JWT_CLE_PRIVEE=AAA\nJWT_CLE_PUBLIQUE=BBB\nTOTP_CLE_CHIFFREMENT=CCC\nJWT_SECRET=ancien\n");

        List<String> faits = GenererClesJwt.executer(f, false);

        assertThat(Files.readString(f)).isEqualTo("JWT_CLE_PRIVEE=AAA\nJWT_CLE_PUBLIQUE=BBB\nTOTP_CLE_CHIFFREMENT=CCC\nJWT_SECRET=ancien\n");
        assertThat(faits).anyMatch(l -> l.contains("inchangees")).anyMatch(l -> l.contains("JWT_SECRET laissee"));

        GenererClesJwt.executer(f, true);

        assertThat(valeur(f, "JWT_CLE_PRIVEE")).isNotEqualTo("AAA");
        assertThat(valeur(f, "JWT_CLE_PUBLIQUE")).isNotEqualTo("BBB");
        assertThat(valeur(f, "TOTP_CLE_CHIFFREMENT")).isEqualTo("CCC");
        assertThat(valeur(f, "JWT_SECRET")).isEqualTo("ancien");
    }

    @Test
    void ajouteLesVariablesAbsentesEtGardeLesFinsDeLigneWindows() throws Exception {
        Path f = env("POSTGRES_PASSWORD=x\r\n");

        GenererClesJwt.executer(f, false);

        String contenu = Files.readString(f);
        assertThat(contenu).startsWith("POSTGRES_PASSWORD=x\r\n").endsWith("\r\n").doesNotContain("\r\r");
        assertThat(contenu.replace("\r\n", "")).doesNotContain("\n");
        assertThat(valeur(f, "JWT_CLE_PRIVEE")).isNotEmpty();
        assertThat(valeur(f, "TOTP_CLE_CHIFFREMENT")).isNotEmpty();
    }

    @Test
    void ligneDeCommandeSuccesEtErreurs() throws Exception {
        Path f = env("TOTP_CLE_CHIFFREMENT=CCC\n");
        ByteArrayOutputStream sortie = new ByteArrayOutputStream();
        ByteArrayOutputStream erreurs = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(sortie, true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(erreurs, true, StandardCharsets.UTF_8);

        assertThat(GenererClesJwt.lancer(new String[] {f.toString()}, out, err)).isZero();
        assertThat(sortie.toString(StandardCharsets.UTF_8)).contains("aucune cle affichee", "kid = ")
                .doesNotContain(valeur(f, "JWT_CLE_PRIVEE"));

        assertThat(GenererClesJwt.lancer(new String[] {}, out, err)).isEqualTo(2);
        assertThat(GenererClesJwt.lancer(new String[] {f.toString(), "--autre"}, out, err)).isEqualTo(2);
        assertThat(GenererClesJwt.lancer(new String[] {dossier.resolve("absent.env").toString()}, out, err)).isEqualTo(1);
        assertThat(erreurs.toString(StandardCharsets.UTF_8)).contains("Usage", "introuvable");
    }

    @Test
    void kidIdentiqueACeluiDeJjwt() throws Exception {
        Path f = env("");
        GenererClesJwt.executer(f, false);
        RSAPublicKey publique = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
                new X509EncodedKeySpec(Base64.getDecoder().decode(valeur(f, "JWT_CLE_PUBLIQUE"))));

        assertThat(GenererClesJwt.kid(publique)).isEqualTo(Jwks.builder().key(publique).idFromThumbprint().build().getId());
    }
}
