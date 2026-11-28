package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bloodlink.auth.dto.RegisterRequest;
import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.RoleNonAutoriseException;
import com.bloodlink.auth.repository.UtilisateurRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Inscription : role DONNEUR par defaut, role ADMIN toujours refuse [SCRUM-246]. */
class AuthServiceRegisterTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final VerificationEmailService verification = mock(VerificationEmailService.class);
    private final AuthService service = new AuthService(utilisateurs, encoder, mock(JwtService.class),
            mock(OtpService.class), verification, mock(DeuxFacteursService.class), false);

    @BeforeEach
    void base() {
        when(encoder.encode(any())).thenReturn("hash");
        when(utilisateurs.save(any(Utilisateur.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private static RegisterRequest demande(Role role) {
        return new RegisterRequest("Amal", "amal@bloodlink.ma", "Idammen2026!", role);
    }

    private Utilisateur compteEnregistre() {
        ArgumentCaptor<Utilisateur> captor = ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurs).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void sansRoleLeCompteEstDonneur() {
        service.register(demande(null));

        Utilisateur compte = compteEnregistre();
        assertThat(compte.getRole()).isEqualTo(Role.DONNEUR);
        // Le code de verification part quand meme : le compte reste a activer par e-mail
        verify(verification).envoyerCode(compte);
    }

    @Test
    void avecLeRoleDonneurLeCompteEstDonneur() {
        service.register(demande(Role.DONNEUR));

        assertThat(compteEnregistre().getRole()).isEqualTo(Role.DONNEUR);
    }

    @Test
    void personneNePeutSInscrireCommeAdmin() {
        assertThatThrownBy(() -> service.register(demande(Role.ADMIN)))
                .isInstanceOf(RoleNonAutoriseException.class);

        verify(utilisateurs, never()).save(any());
        verifyNoInteractions(verification);
    }
}
