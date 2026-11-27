package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class TotpServiceTest {

    // Secret des vecteurs de test de la RFC 6238 (annexe B, SHA1)
    private static final byte[] CLE_RFC = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);
    private static final String SECRET_RFC = TotpService.base32(CLE_RFC);

    private static TotpService a(long epochSecondes) {
        return new TotpService(Clock.fixed(Instant.ofEpochSecond(epochSecondes), ZoneOffset.UTC));
    }

    @Test
    void vecteursRfc6238() {
        // Valeurs officielles a 8 chiffres, on garde les 6 derniers
        assertThat(TotpService.calculer(CLE_RFC, 59 / 30)).isEqualTo("287082");
        assertThat(TotpService.calculer(CLE_RFC, 1111111109L / 30)).isEqualTo("081804");
        assertThat(TotpService.calculer(CLE_RFC, 1111111111L / 30)).isEqualTo("050471");
        assertThat(TotpService.calculer(CLE_RFC, 1234567890L / 30)).isEqualTo("005924");
        assertThat(TotpService.calculer(CLE_RFC, 2000000000L / 30)).isEqualTo("279037");
    }

    @Test
    void base32AllerRetour() {
        assertThat(SECRET_RFC).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
        assertThat(TotpService.decoderBase32(SECRET_RFC)).isEqualTo(CLE_RFC);
        String secret = new TotpService().nouveauSecret();
        assertThat(secret).hasSize(32).matches("[A-Z2-7]+");
    }

    @Test
    void accepteLeCodeCourantEtUnCreneauDeDecalage() {
        TotpService totp = a(1111111111L);
        long creneau = 1111111111L / 30;
        assertThat(totp.verifier(SECRET_RFC, "050471", -1)).hasValue(creneau);
        assertThat(totp.verifier(SECRET_RFC, TotpService.calculer(CLE_RFC, creneau - 1), -1)).hasValue(creneau - 1);
        assertThat(totp.verifier(SECRET_RFC, TotpService.calculer(CLE_RFC, creneau + 1), -1)).hasValue(creneau + 1);
    }

    @Test
    void refuseUnCodeTropVieuxOuFaux() {
        TotpService totp = a(1111111111L);
        long creneau = 1111111111L / 30;
        assertThat(totp.verifier(SECRET_RFC, TotpService.calculer(CLE_RFC, creneau - 2), -1)).isEmpty();
        assertThat(totp.verifier(SECRET_RFC, "000000", -1)).isEmpty();
        assertThat(totp.verifier(SECRET_RFC, "12a456", -1)).isEmpty();
        assertThat(totp.verifier(SECRET_RFC, null, -1)).isEmpty();
    }

    @Test
    void antiRejeuUnCodeNeSertQuUneFois() {
        TotpService totp = a(1111111111L);
        long creneau = 1111111111L / 30;
        assertThat(totp.verifier(SECRET_RFC, "050471", creneau)).isEmpty();
    }

    @Test
    void lienOtpauth() {
        assertThat(new TotpService().lienOtpauth("BloodLink", "a+b@x.ma", "ABC"))
                .isEqualTo("otpauth://totp/BloodLink:a%2Bb%40x.ma?secret=ABC&issuer=BloodLink"
                        + "&algorithm=SHA1&digits=6&period=30");
    }
}
