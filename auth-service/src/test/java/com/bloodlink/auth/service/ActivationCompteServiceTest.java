package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.TokenActivation;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.ActivationInvalideException;
import com.bloodlink.auth.repository.TokenActivationRepository;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Lien d'activation : jeton jamais stocke en clair, usage unique, expiration [SCRUM-251]. */
class ActivationCompteServiceTest {

    private final TokenActivationRepository tokens = mock(TokenActivationRepository.class);
    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);

    @SuppressWarnings("unchecked")
    private ActivationCompteService service() {
        ObjectProvider<JavaMailSender> provider = mock(ObjectProvider.class); // pas de Gmail : lien dans les logs
        return new ActivationCompteService(tokens, utilisateurs, encoder, provider, "", "http://localhost:5173", 48);
    }

    private static Utilisateur centre() {
        Utilisateur u = new Utilisateur();
        u.setNom("Centre Fes");
        u.setEmail("contact@centrefes.ma");
        u.setRole(Role.CENTRE);
        u.setEmailVerifie(false);
        return u;
    }

    @Test
    void leLienContientLeJetonMaisSeuleSonEmpreinteEstStockee() {
        String lien = service().envoyerLien(centre());

        String jeton = lien.substring(lien.indexOf("token=") + 6);
        assertThat(lien).startsWith("http://localhost:5173/activer-compte?token=");
        ArgumentCaptor<TokenActivation> stocke = ArgumentCaptor.forClass(TokenActivation.class);
        verify(tokens).save(stocke.capture());
        assertThat(stocke.getValue().getTokenHash()).isNotEqualTo(jeton);
        assertThat(stocke.getValue().getTokenHash()).isEqualTo(ActivationCompteService.empreinte(jeton));
        assertThat(stocke.getValue().getDateExpiration()).isAfter(LocalDateTime.now().plusHours(47));
    }

    @Test
    void leCentreChoisitSonMotDePasseEtLeLienNeSertPlus() {
        Utilisateur centre = centre();
        TokenActivation fiche = new TokenActivation();
        fiche.setUtilisateurId(7L);
        fiche.setTokenHash(ActivationCompteService.empreinte("jeton-test"));
        fiche.setDateExpiration(LocalDateTime.now().plusHours(1));
        when(tokens.findByTokenHash(ActivationCompteService.empreinte("jeton-test"))).thenReturn(Optional.of(fiche));
        when(utilisateurs.findById(7L)).thenReturn(Optional.of(centre));
        when(encoder.encode("Idammen2026!")).thenReturn("hash-bcrypt");

        service().activer("jeton-test", "Idammen2026!");

        assertThat(centre.getMotDePasse()).isEqualTo("hash-bcrypt");
        assertThat(centre.isEmailVerifie()).isTrue();
        verify(utilisateurs).save(centre);
        verify(tokens).delete(fiche); // usage unique
    }

    @Test
    void unLienExpireEstRefuse() {
        TokenActivation fiche = new TokenActivation();
        fiche.setUtilisateurId(7L);
        fiche.setDateExpiration(LocalDateTime.now().minusMinutes(1));
        when(tokens.findByTokenHash(any())).thenReturn(Optional.of(fiche));

        assertThatThrownBy(() -> service().activer("jeton-test", "Idammen2026!"))
                .isInstanceOf(ActivationInvalideException.class);
        verify(utilisateurs, never()).save(any());
    }

    @Test
    void unLienInconnuOuDejaUtiliseEstRefuse() {
        when(tokens.findByTokenHash(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().activer("faux-jeton", "Idammen2026!"))
                .isInstanceOf(ActivationInvalideException.class);
        verify(utilisateurs, never()).save(any());
    }
}
