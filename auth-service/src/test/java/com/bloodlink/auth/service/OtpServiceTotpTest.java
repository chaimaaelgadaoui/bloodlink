package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bloodlink.auth.exception.OtpInvalideException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

class OtpServiceTotpTest {

    @Test
    void unCodeFixeSansAutorisationEmpecheLeDemarrage() {
        assertThatThrownBy(() -> new OtpService(300, 5, 30, "654321", false, "", emptyProvider()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("OTP_CODE_FIXE_AUTORISE");
    }

    @Test
    void sansCodeFixeLAutorisationNeChangeRien() {
        OtpService aleatoire = new OtpService(300, 5, 30, "  ", true, "", emptyProvider());
        String defi = aleatoire.creer(7L, "a@b.ma").defiId();
        assertThatThrownBy(() -> aleatoire.verifier(defi, "654321", (id, code) -> false))
                .isInstanceOf(OtpInvalideException.class);
    }

    @SuppressWarnings("unchecked")
    private final OtpService service = new OtpService(300, 5, 30, "", false, "",
            org.mockito.Mockito.mock(ObjectProvider.class));

    @Test
    void defiTotpUtiliseLeVerificateur() {
        String defi = service.creerTotp(7L, "a@b.ma").defiId();
        assertThat(service.verifier(defi, "123456", (id, code) -> id == 7L && code.equals("123456"))).isEqualTo(7L);
        // usage unique
        assertThatThrownBy(() -> service.verifier(defi, "123456", (id, code) -> true))
                .isInstanceOf(OtpInvalideException.class);
    }

    @Test
    void defiTotpCinqEssaisMax() {
        String defi = service.creerTotp(7L, "a@b.ma").defiId();
        for (int i = 0; i < 4; i++) {
            assertThatThrownBy(() -> service.verifier(defi, "000000", (id, code) -> false))
                    .hasMessage("Code incorrect");
        }
        assertThatThrownBy(() -> service.verifier(defi, "000000", (id, code) -> false))
                .hasMessage("Trop d'essais, reconnectez-vous");
    }

    @Test
    void pasDeRenvoiPourUnDefiTotp() {
        String defi = service.creerTotp(7L, "a@b.ma").defiId();
        assertThatThrownBy(() -> service.renvoyer(defi)).isInstanceOf(OtpInvalideException.class);
    }

    @Test
    void unDefiEmailNAcceptePasLeVerificateurTotp() {
        OtpService fixe = new OtpService(300, 5, 30, "654321", true, "", emptyProvider());
        String defi = fixe.creer(7L, "a@b.ma").defiId();
        assertThatThrownBy(() -> fixe.verifier(defi, "111111", (id, code) -> true))
                .isInstanceOf(OtpInvalideException.class);
        assertThat(fixe.verifier(defi, "654321", (id, code) -> false)).isEqualTo(7L);
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<JavaMailSender> emptyProvider() {
        return org.mockito.Mockito.mock(ObjectProvider.class);
    }

    @Test
    void utilisateurDuDefiTotp() {
        String defi = service.creerTotp(7L, "a@b.ma").defiId();
        assertThat(service.utilisateurDuDefiTotp(defi)).isEqualTo(7L);
        // lecture sans consommer le defi
        assertThat(service.utilisateurDuDefiTotp(defi)).isEqualTo(7L);
        assertThatThrownBy(() -> service.utilisateurDuDefiTotp("inconnu")).isInstanceOf(OtpInvalideException.class);
        OtpService fixe = new OtpService(300, 5, 30, "654321", true, "", emptyProvider());
        String defiEmail = fixe.creer(7L, "a@b.ma").defiId();
        assertThatThrownBy(() -> fixe.utilisateurDuDefiTotp(defiEmail)).isInstanceOf(OtpInvalideException.class);
    }
}
