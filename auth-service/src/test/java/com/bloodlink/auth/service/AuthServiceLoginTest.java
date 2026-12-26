package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bloodlink.auth.dto.LoginRequest;
import com.bloodlink.auth.dto.OtpDefiResponse;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthServiceLoginTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final JavaMailSender mail = mock(JavaMailSender.class);
    private final DeuxFacteursService deuxFacteurs = mock(DeuxFacteursService.class);
    private Utilisateur u;

    @BeforeEach
    void compte() {
        u = new Utilisateur();
        u.setEmail("donneur@bloodlink.ma");
        u.setMotDePasse("hash");
        u.setEmailVerifie(true);
        when(utilisateurs.findByEmail("donneur@bloodlink.ma")).thenReturn(Optional.of(u));
        when(encoder.matches(any(), any())).thenReturn(true);
    }

    @SuppressWarnings("unchecked")
    private AuthService service(boolean obligatoire) {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mail);
        // expediteur renseigne : si un e-mail partait, le mock le verrait
        OtpService otp = new OtpService(300, 5, 30, "", false, "noreply@bloodlink.ma", provider);
        return new AuthService(utilisateurs, encoder, mock(JwtService.class), otp,
                mock(VerificationEmailService.class), deuxFacteurs, obligatoire);
    }

    private OtpDefiResponse login(AuthService service) {
        return service.login(new LoginRequest("donneur@bloodlink.ma", "Idammen2026!"));
    }

    @Test
    void obligatoireSansAppliDemandeLeScanEtN_envoieAucunEmail() {
        OtpDefiResponse r = login(service(true));
        assertThat(r.methode()).isEqualTo("TOTP_SETUP");
        assertThat(r.email()).isNull();
        verifyNoInteractions(mail);
    }

    @Test
    void avecAppliActiveCodeDeLAppliSansEmail() {
        u.setTotpActive(true);
        OtpDefiResponse r = login(service(true));
        assertThat(r.methode()).isEqualTo("TOTP");
        verifyNoInteractions(mail);
    }

    @Test
    void nonObligatoireSansAppliGardeLEmail() {
        OtpDefiResponse r = login(service(false));
        assertThat(r.methode()).isEqualTo("EMAIL");
        assertThat(r.email()).isEqualTo("d***r@bloodlink.ma");
        org.mockito.Mockito.verify(mail).send(any(org.springframework.mail.SimpleMailMessage.class));
    }

    @Test
    void nonObligatoireAvecAppliActiveSansEmail() {
        u.setTotpActive(true);
        assertThat(login(service(false)).methode()).isEqualTo("TOTP");
        verifyNoInteractions(mail);
    }
}
