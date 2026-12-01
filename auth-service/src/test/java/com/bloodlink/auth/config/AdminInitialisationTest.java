package com.bloodlink.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.repository.UtilisateurRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Creation du premier admin depuis ADMIN_EMAIL / ADMIN_MOT_DE_PASSE [SCRUM-251]. */
class AdminInitialisationTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);

    /** Mot de passe de test uniquement (assez long pour passer le controle). */
    private static final String MDP_TEST = "Test-Admin-2026!";

    private void demarrer(String email, String motDePasse) {
        new AdminInitialisation(utilisateurs, encoder, email, motDePasse).run(null);
    }

    @Test
    void creeLAdminAvecUnMotDePasseHache() {
        when(utilisateurs.existsByEmail("admin@bloodlink.ma")).thenReturn(false);
        when(encoder.encode(MDP_TEST)).thenReturn("hash-bcrypt");

        demarrer("  Admin@BloodLink.ma ", MDP_TEST);

        ArgumentCaptor<Utilisateur> captor = ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurs).save(captor.capture());
        Utilisateur admin = captor.getValue();
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        assertThat(admin.getEmail()).isEqualTo("admin@bloodlink.ma");
        assertThat(admin.getMotDePasse()).isEqualTo("hash-bcrypt"); // jamais le mot de passe en clair
        assertThat(admin.isEmailVerifie()).isTrue();
    }

    @Test
    void neModifiePasUnAdminDejaPresent() {
        when(utilisateurs.existsByEmail("admin@bloodlink.ma")).thenReturn(true);

        demarrer("admin@bloodlink.ma", MDP_TEST);

        verify(utilisateurs, never()).save(any());
    }

    @Test
    void neCreeRienSansVariables() {
        demarrer("", "");

        verify(utilisateurs, never()).save(any());
    }

    @Test
    void refuseUnMotDePasseTropCourt() {
        demarrer("admin@bloodlink.ma", "court");

        verify(utilisateurs, never()).save(any());
    }
}
