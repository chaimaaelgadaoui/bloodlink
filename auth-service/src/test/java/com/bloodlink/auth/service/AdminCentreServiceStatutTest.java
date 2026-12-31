package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.bloodlink.auth.client.CentreClient;
import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.event.CentreStatutChange;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Desactiver ou reactiver un centre annonce le changement (publie sur Kafka apres le commit). */
class AdminCentreServiceStatutTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final List<Object> evenements = new ArrayList<>();
    private final AdminCentreService service = new AdminCentreService(utilisateurs, mock(PasswordEncoder.class),
            mock(CentreClient.class), mock(ActivationCompteService.class), evenements::add);

    private Utilisateur compte(Role role) {
        Utilisateur u = new Utilisateur();
        u.setNom("Centre de test");
        u.setEmail("centre@bloodlink.ma");
        u.setRole(role);
        u.setActif(true);
        return u;
    }

    @Test
    void desactiverAnnonceActifFaux() {
        when(utilisateurs.findById(5L)).thenReturn(Optional.of(compte(Role.CENTRE)));
        when(utilisateurs.save(any())).thenAnswer(i -> i.getArgument(0));

        service.changerStatut(5L, false);

        assertThat(evenements).singleElement().isInstanceOfSatisfying(CentreStatutChange.class, e -> {
            assertThat(e.utilisateurId()).isEqualTo(5L);
            assertThat(e.actif()).isFalse();
            assertThat(e.dateChangement()).isNotNull();
        });
    }

    @Test
    void reactiverAnnonceActifVrai() {
        when(utilisateurs.findById(5L)).thenReturn(Optional.of(compte(Role.CENTRE)));
        when(utilisateurs.save(any())).thenAnswer(i -> i.getArgument(0));

        service.changerStatut(5L, true);

        assertThat(evenements).singleElement()
                .isInstanceOfSatisfying(CentreStatutChange.class, e -> assertThat(e.actif()).isTrue());
    }

    @Test
    void compteIntrouvableOuPasCentreAucunEvenement() {
        when(utilisateurs.findById(9L)).thenReturn(Optional.of(compte(Role.DONNEUR)));

        assertThatThrownBy(() -> service.changerStatut(9L, false)).isInstanceOf(RuntimeException.class);
        assertThat(evenements).isEmpty();
    }
}
