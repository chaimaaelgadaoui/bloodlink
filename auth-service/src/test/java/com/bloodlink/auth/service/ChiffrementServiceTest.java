package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class ChiffrementServiceTest {

    /** Cle AES-256 aleatoire, propre au test (aucun secret dans le code). */
    static String cleAleatoire() {
        byte[] cle = new byte[32];
        new SecureRandom().nextBytes(cle);
        return Base64.getEncoder().encodeToString(cle);
    }

    private final ChiffrementService service = new ChiffrementService(cleAleatoire());

    @Test
    void chiffreEtDechiffre() {
        String chiffre = service.chiffrer("GEZDGNBVGY3TQOJQ");
        assertThat(chiffre).doesNotContain("GEZDGNBVGY3TQOJQ");
        assertThat(service.dechiffrer(chiffre)).isEqualTo("GEZDGNBVGY3TQOJQ");
        // IV aleatoire : deux chiffrements du meme secret different
        assertThat(service.chiffrer("GEZDGNBVGY3TQOJQ")).isNotEqualTo(chiffre);
    }

    @Test
    void refuseUnTexteModifie() {
        byte[] octets = Base64.getDecoder().decode(service.chiffrer("secret"));
        octets[octets.length - 1] ^= 1;
        String falsifie = Base64.getEncoder().encodeToString(octets);
        assertThatThrownBy(() -> service.dechiffrer(falsifie)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void autreCleNePeutPasDechiffrer() {
        String cle = Base64.getEncoder().encodeToString(new byte[32]);
        ChiffrementService autre = new ChiffrementService(cle);
        assertThatThrownBy(() -> autre.dechiffrer(service.chiffrer("secret"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cleDeMauvaiseTailleRefusee() {
        String cle = Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> new ChiffrementService(cle)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cleAbsenteRefusee() {
        // [RS256] plus de cle derivee de la cle des jetons : sans TOTP_CLE_CHIFFREMENT, le service ne demarre pas
        assertThatThrownBy(() -> new ChiffrementService("")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TOTP_CLE_CHIFFREMENT");
        assertThatThrownBy(() -> new ChiffrementService(null)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cleQuiNEstPasDuBase64Refusee() {
        assertThatThrownBy(() -> new ChiffrementService("pas du base64 !")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Base64");
    }

    @Test
    void memeCleRelitLesSecretsDejaEnregistres() {
        // Redemarrage du service avec la meme cle : les secrets 2FA en base restent lisibles
        String cle = cleAleatoire();
        String enBase = new ChiffrementService(cle).chiffrer("GEZDGNBVGY3TQOJQ");
        assertThat(new ChiffrementService(cle).dechiffrer(enBase)).isEqualTo("GEZDGNBVGY3TQOJQ");
    }
}
