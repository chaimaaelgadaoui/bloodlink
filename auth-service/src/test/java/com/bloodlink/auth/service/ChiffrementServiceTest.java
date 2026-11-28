package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;
import org.junit.jupiter.api.Test;

class ChiffrementServiceTest {

    private final ChiffrementService service = new ChiffrementService("", "secret-jwt-de-test");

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
        ChiffrementService autre = new ChiffrementService(cle, "x");
        assertThatThrownBy(() -> autre.dechiffrer(service.chiffrer("secret"))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cleDeMauvaiseTailleRefusee() {
        String cle = Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> new ChiffrementService(cle, "x")).isInstanceOf(IllegalStateException.class);
    }
}
