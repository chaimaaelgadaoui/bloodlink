package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.bloodlink.auth.dto.CompteCentreResponse;
import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.CompteCentreIntrouvableException;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Liste, desactivation et reactivation des comptes centre par l'admin [SCRUM-251]. */
class AdminCentreServiceTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final AdminCentreService service = new AdminCentreService(utilisateurs);

    private static Utilisateur compte(String nom, Role role) {
        Utilisateur u = new Utilisateur();
        u.setNom(nom);
        u.setEmail(nom.toLowerCase().replace(" ", ".") + "@bloodlink.ma");
        u.setRole(role);
        u.setEmailVerifie(true);
        return u;
    }

    @Test
    void listeLesComptesCentre() {
        when(utilisateurs.findByRoleOrderByNomAsc(Role.CENTRE)).thenReturn(List.of(compte("Centre Rabat", Role.CENTRE)));

        List<CompteCentreResponse> liste = service.lister();

        assertThat(liste).hasSize(1);
        assertThat(liste.get(0).nom()).isEqualTo("Centre Rabat");
        assertThat(liste.get(0).actif()).isTrue(); // pas encore de valeur : actif
    }

    @Test
    void desactiveEtReactiveUnCentreSansLeSupprimer() {
        Utilisateur centre = compte("Centre Fes", Role.CENTRE);
        when(utilisateurs.findById(5L)).thenReturn(Optional.of(centre));
        when(utilisateurs.save(any(Utilisateur.class))).thenAnswer(i -> i.getArgument(0));

        assertThat(service.changerStatut(5L, false).actif()).isFalse();
        assertThat(service.changerStatut(5L, true).actif()).isTrue();
        verify(utilisateurs, never()).delete(any()); // les donnees sont conservees
    }

    @Test
    void unDonneurNePeutPasEtreGereCommeUnCentre() {
        when(utilisateurs.findById(2L)).thenReturn(Optional.of(compte("Youssef", Role.DONNEUR)));

        assertThatThrownBy(() -> service.changerStatut(2L, false))
                .isInstanceOf(CompteCentreIntrouvableException.class);
        verify(utilisateurs, never()).save(any());
    }

    @Test
    void unIdInconnuDonneUneErreur() {
        when(utilisateurs.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.changerStatut(99L, true))
                .isInstanceOf(CompteCentreIntrouvableException.class);
    }
}
