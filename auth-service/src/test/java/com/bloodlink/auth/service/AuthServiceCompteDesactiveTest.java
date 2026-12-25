package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bloodlink.auth.dto.LoginRequest;
import com.bloodlink.auth.dto.OtpDefiResponse;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.CompteDesactiveException;
import com.bloodlink.auth.exception.IdentifiantsInvalidesException;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Connexion d'un compte desactive / reactive par l'administrateur [SCRUM-251]. */
class AuthServiceCompteDesactiveTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private Utilisateur centre;

    @BeforeEach
    void compte() {
        centre = new Utilisateur();
        centre.setEmail("centre@bloodlink.ma");
        centre.setMotDePasse("hash");
        centre.setEmailVerifie(true);
        when(utilisateurs.findByEmail("centre@bloodlink.ma")).thenReturn(Optional.of(centre));
    }

    @SuppressWarnings("unchecked")
    private AuthService service() {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(mock(JavaMailSender.class));
        OtpService otp = new OtpService(300, 5, 30, "", false, "noreply@bloodlink.ma", provider);
        return new AuthService(utilisateurs, encoder, mock(JwtService.class), otp,
                mock(VerificationEmailService.class), mock(DeuxFacteursService.class), true);
    }

    private OtpDefiResponse login() {
        return service().login(new LoginRequest("centre@bloodlink.ma", "Idammen2026!"));
    }

    @Test
    void unCompteDesactiveNePeutPlusSeConnecter() {
        when(encoder.matches(any(), any())).thenReturn(true);
        centre.setActif(false);

        assertThatThrownBy(this::login).isInstanceOf(CompteDesactiveException.class);
    }

    @Test
    void sansLeBonMotDePasseOnNeSaitPasQueLeCompteEstDesactive() {
        // Securite : le statut du compte n'est revele qu'a quelqu'un qui connait le mot de passe
        when(encoder.matches(any(), any())).thenReturn(false);
        centre.setActif(false);

        assertThatThrownBy(this::login).isInstanceOf(IdentifiantsInvalidesException.class);
    }

    @Test
    void unCompteReactivePeutDeNouveauSeConnecter() {
        when(encoder.matches(any(), any())).thenReturn(true);
        centre.setActif(false);
        centre.setActif(true);

        assertThat(login().otpRequis()).isTrue(); // la double authentification est demandee, comme d'habitude
    }

    @Test
    void lesComptesExistantsRestentActifs() {
        // Les comptes crees avant SCRUM-251 n'ont pas de valeur pour "actif" (null) : ils ne sont pas bloques
        when(encoder.matches(any(), any())).thenReturn(true);

        assertThat(centre.isActif()).isTrue();
        assertThat(login().otpRequis()).isTrue();
    }
}
