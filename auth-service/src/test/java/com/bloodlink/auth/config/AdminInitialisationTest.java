package com.bloodlink.auth.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.repository.CodeSecoursRepository;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Creation du premier admin depuis ADMIN_EMAIL / ADMIN_MOT_DE_PASSE [SCRUM-251], et secours 2FA [SCRUM-256]. */
class AdminInitialisationTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final CodeSecoursRepository codesSecours = mock(CodeSecoursRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);

    /** Mot de passe de test uniquement (assez long pour passer le controle). */
    private static final String MDP_TEST = "Test-Admin-2026!";

    private void demarrer(String email, String motDePasse) {
        demarrer(email, motDePasse, false);
    }

    private void demarrer(String email, String motDePasse, boolean reinitialiser2fa) {
        new AdminInitialisation(utilisateurs, codesSecours, encoder, email, motDePasse, reinitialiser2fa).run(null);
    }

    private static Utilisateur compteAvec2fa(Role role) {
        Utilisateur u = new Utilisateur();
        u.setNom("Compte de test");
        u.setEmail("admin@bloodlink.ma");
        u.setRole(role);
        u.setTotpActive(true);
        u.setTotpSecretChiffre("v1:secret-chiffre");
        u.setTotpDernierCreneau(12345L);
        return u;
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
        assertThat(admin.isTotpActive()).isFalse(); // 1re connexion : le QR code sera montre (TOTP_SETUP)
    }

    @Test
    void neModifiePasUnAdminDejaPresent() {
        when(utilisateurs.existsByEmail("admin@bloodlink.ma")).thenReturn(true);

        demarrer("admin@bloodlink.ma", MDP_TEST);

        verify(utilisateurs, never()).save(any());
        verify(codesSecours, never()).deleteByUtilisateurId(anyLong());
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

    @Test
    void reinitialiserLa2faDeLAdminMontreDeNouveauLeQrCode() {
        Utilisateur admin = compteAvec2fa(Role.ADMIN);
        when(utilisateurs.existsByEmail("admin@bloodlink.ma")).thenReturn(true);
        when(utilisateurs.findByEmail("admin@bloodlink.ma")).thenReturn(Optional.of(admin));

        demarrer("admin@bloodlink.ma", MDP_TEST, true);

        assertThat(admin.isTotpActive()).isFalse();
        assertThat(admin.getTotpSecretChiffre()).isNull();
        assertThat(admin.getTotpDernierCreneau()).isEqualTo(-1L);
        verify(utilisateurs).save(admin);
        verify(codesSecours).deleteByUtilisateurId(admin.getId());
    }

    @Test
    void laReinitialisationNeTouchePasUnCompteQuiNEstPasAdmin() {
        Utilisateur donneur = compteAvec2fa(Role.DONNEUR);
        when(utilisateurs.existsByEmail("admin@bloodlink.ma")).thenReturn(true);
        when(utilisateurs.findByEmail("admin@bloodlink.ma")).thenReturn(Optional.of(donneur));

        demarrer("admin@bloodlink.ma", MDP_TEST, true);

        assertThat(donneur.isTotpActive()).isTrue();
        verify(utilisateurs, never()).save(any());
        verify(codesSecours, never()).deleteByUtilisateurId(anyLong());
    }
}
