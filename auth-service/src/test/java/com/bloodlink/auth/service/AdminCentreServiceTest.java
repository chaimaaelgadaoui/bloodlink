package com.bloodlink.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;

import com.bloodlink.auth.client.CentreClient;
import com.bloodlink.auth.client.CentreClient.FicheCentre;
import com.bloodlink.auth.dto.CompteCentreResponse;
import com.bloodlink.auth.dto.CreationCentreRequest;
import com.bloodlink.auth.entity.Role;
import com.bloodlink.auth.entity.Utilisateur;
import com.bloodlink.auth.exception.CompteCentreIntrouvableException;
import com.bloodlink.auth.exception.EmailDejaUtiliseException;
import com.bloodlink.auth.exception.ServiceCentreIndisponibleException;
import com.bloodlink.auth.repository.UtilisateurRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Liste, creation, desactivation et reactivation des comptes centre par l'admin [SCRUM-251]. */
class AdminCentreServiceTest {

    private final UtilisateurRepository utilisateurs = mock(UtilisateurRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final CentreClient centreClient = mock(CentreClient.class);
    private final ActivationCompteService activation = mock(ActivationCompteService.class);
    private final AdminCentreService service = new AdminCentreService(utilisateurs, encoder, centreClient, activation, evenement -> { });

    private static Utilisateur compte(String nom, Role role) {
        Utilisateur u = new Utilisateur();
        u.setNom(nom);
        u.setEmail(nom.toLowerCase().replace(" ", ".") + "@bloodlink.ma");
        u.setRole(role);
        u.setEmailVerifie(true);
        return u;
    }

    private static CreationCentreRequest demande() {
        return new CreationCentreRequest("Centre Fes", " Contact@CentreFes.ma ", "Avenue Hassan II", "Fes",
                34.03, -5.0, "0535000000");
    }

    @Test
    void listeLesCentresAvecLeurVille() {
        when(utilisateurs.findByRoleOrderByNomAsc(Role.CENTRE)).thenReturn(List.of(compte("Centre Rabat", Role.CENTRE)));
        when(centreClient.lireFiches(anyList())).thenReturn(List.of(
                new FicheCentre(null, "Centre Rabat", "Rue 1", "Rabat", 34.0, -6.8, null)));

        List<CompteCentreResponse> liste = service.lister();

        assertThat(liste).hasSize(1);
        assertThat(liste.get(0).nom()).isEqualTo("Centre Rabat");
        assertThat(liste.get(0).ville()).isEqualTo("Rabat");
        assertThat(liste.get(0).actif()).isTrue();
    }

    @Test
    void laListeResteAfficheeSiLeCenterServiceEstArrete() {
        when(utilisateurs.findByRoleOrderByNomAsc(Role.CENTRE)).thenReturn(List.of(compte("Centre Rabat", Role.CENTRE)));
        when(centreClient.lireFiches(anyList())).thenThrow(new IllegalStateException("center-service arrete"));

        List<CompteCentreResponse> liste = service.lister();

        assertThat(liste).hasSize(1);
        assertThat(liste.get(0).ville()).isNull();
    }

    @Test
    void creeLeCompteLaFicheEtEnvoieLeLienSansConnaitreLeMotDePasse() {
        when(utilisateurs.existsByEmail("contact@centrefes.ma")).thenReturn(false);
        when(encoder.encode(any())).thenReturn("hash-aleatoire");
        when(utilisateurs.save(any(Utilisateur.class))).thenAnswer(i -> i.getArgument(0));

        CompteCentreResponse reponse = service.creer(demande());

        ArgumentCaptor<Utilisateur> compte = ArgumentCaptor.forClass(Utilisateur.class);
        verify(utilisateurs).save(compte.capture());
        assertThat(compte.getValue().getRole()).isEqualTo(Role.CENTRE);
        assertThat(compte.getValue().getEmail()).isEqualTo("contact@centrefes.ma");
        assertThat(compte.getValue().isEmailVerifie()).isFalse(); // a activer par le centre
        assertThat(compte.getValue().getMotDePasse()).isEqualTo("hash-aleatoire");

        ArgumentCaptor<FicheCentre> fiche = ArgumentCaptor.forClass(FicheCentre.class);
        verify(centreClient).creerFiche(fiche.capture());
        assertThat(fiche.getValue().ville()).isEqualTo("Fes");
        verify(activation).envoyerLien(compte.getValue());
        assertThat(reponse.ville()).isEqualTo("Fes");
    }

    @Test
    void refuseUnEmailDejaUtilise() {
        when(utilisateurs.existsByEmail("contact@centrefes.ma")).thenReturn(true);

        assertThatThrownBy(() -> service.creer(demande())).isInstanceOf(EmailDejaUtiliseException.class);
        verify(utilisateurs, never()).save(any());
        verifyNoInteractions(centreClient, activation);
    }

    @Test
    void siLeCenterServiceEchoueRienNEstEnvoye() {
        when(utilisateurs.existsByEmail(any())).thenReturn(false);
        when(utilisateurs.save(any(Utilisateur.class))).thenAnswer(i -> i.getArgument(0));
        doThrow(new IllegalStateException("center-service arrete")).when(centreClient).creerFiche(any());

        assertThatThrownBy(() -> service.creer(demande())).isInstanceOf(ServiceCentreIndisponibleException.class);
        verifyNoInteractions(activation); // pas d'e-mail pour un compte annule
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
    void renvoieLeLienSeulementSiLeCompteNEstPasActive() {
        Utilisateur nonActive = compte("Centre Fes", Role.CENTRE);
        nonActive.setEmailVerifie(false);
        when(utilisateurs.findById(5L)).thenReturn(Optional.of(nonActive));
        when(utilisateurs.findById(6L)).thenReturn(Optional.of(compte("Centre Rabat", Role.CENTRE)));

        service.renvoyerActivation(5L);
        service.renvoyerActivation(6L);

        verify(activation).envoyerLien(nonActive);
        verify(activation, never()).envoyerLien(org.mockito.ArgumentMatchers.argThat(u -> "Centre Rabat".equals(u.getNom())));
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
