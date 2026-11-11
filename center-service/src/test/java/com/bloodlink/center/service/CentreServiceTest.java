package com.bloodlink.center.service;

import java.util.List;
import java.util.Optional;

import com.bloodlink.center.dto.CentreRequest;
import com.bloodlink.center.dto.CentreResponse;
import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.exception.ApiException;
import com.bloodlink.center.repository.CentreRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CentreServiceTest {

    @Mock
    private CentreRepository centreRepository;

    @InjectMocks
    private CentreService service;

    private CentreRequest requete() {
        return new CentreRequest("  Centre Nord ", " 1 rue A ", 33.57, -7.59, "+212600000000");
    }

    private void assertStatut(Runnable action, HttpStatus attendu) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.getStatus()).isEqualTo(attendu));
    }

    @Test
    void verifierAuthentifie_sansHeaderOuIllisible_401() {
        assertStatut(() -> service.verifierAuthentifie(null), HttpStatus.UNAUTHORIZED);
        assertStatut(() -> service.verifierAuthentifie("  "), HttpStatus.UNAUTHORIZED);
        assertStatut(() -> service.verifierAuthentifie("abc"), HttpStatus.UNAUTHORIZED);
        assertThat(service.verifierAuthentifie(" 7 ")).isEqualTo(7L);
    }

    @Test
    void verifierCentre_autreRole_403_et_sansHeader_401() {
        assertStatut(() -> service.verifierCentre("5", "DONNEUR"), HttpStatus.FORBIDDEN);
        assertStatut(() -> service.verifierCentre("5", null), HttpStatus.FORBIDDEN);
        assertStatut(() -> service.verifierCentre(null, "CENTRE"), HttpStatus.UNAUTHORIZED);
        assertThat(service.verifierCentre("5", "CENTRE")).isEqualTo(5L);
    }

    @Test
    void creerOuModifier_sansFicheExistante_cree() {
        when(centreRepository.findByUtilisateurId(5L)).thenReturn(Optional.empty());
        when(centreRepository.saveAndFlush(any(Centre.class))).thenAnswer(i -> {
            Centre c = i.getArgument(0);
            c.setId(10L);
            return c;
        });

        CentreService.Resultat resultat = service.creerOuModifier(5L, requete());

        assertThat(resultat.cree()).isTrue();
        assertThat(resultat.centre().id()).isEqualTo(10L);
        assertThat(resultat.centre().nom()).isEqualTo("Centre Nord");
        ArgumentCaptor<Centre> captor = ArgumentCaptor.forClass(Centre.class);
        verify(centreRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getUtilisateurId()).isEqualTo(5L);
        assertThat(captor.getValue().getAdresse()).isEqualTo("1 rue A");
    }

    @Test
    void creerOuModifier_avecFicheExistante_modifieSansChangerProprietaire() {
        Centre existant = new Centre();
        existant.setId(10L);
        existant.setUtilisateurId(5L);
        existant.setNom("Ancien");
        when(centreRepository.findByUtilisateurId(5L)).thenReturn(Optional.of(existant));
        when(centreRepository.saveAndFlush(existant)).thenReturn(existant);

        CentreService.Resultat resultat = service.creerOuModifier(5L, requete());

        assertThat(resultat.cree()).isFalse();
        assertThat(existant.getId()).isEqualTo(10L);
        assertThat(existant.getUtilisateurId()).isEqualTo(5L);
        assertThat(existant.getNom()).isEqualTo("Centre Nord");
        assertThat(existant.getLatitude()).isEqualTo(33.57);
        assertThat(existant.getLongitude()).isEqualTo(-7.59);
    }

    @Test
    void maFiche_introuvable_404() {
        when(centreRepository.findByUtilisateurId(5L)).thenReturn(Optional.empty());
        assertStatut(() -> service.maFiche(5L), HttpStatus.NOT_FOUND);
    }

    @Test
    void consulter_introuvable_404_et_trouve() {
        when(centreRepository.findById(99L)).thenReturn(Optional.empty());
        assertStatut(() -> service.consulter(99L), HttpStatus.NOT_FOUND);

        Centre c = new Centre();
        c.setId(1L);
        c.setNom("N");
        when(centreRepository.findById(1L)).thenReturn(Optional.of(c));
        assertThat(service.consulter(1L).nom()).isEqualTo("N");
    }

    @Test
    void lister_convertitEnDto() {
        Centre c = new Centre();
        c.setId(1L);
        c.setNom("N");
        when(centreRepository.findAll()).thenReturn(List.of(c));

        List<CentreResponse> liste = service.lister();

        assertThat(liste).hasSize(1);
        assertThat(liste.get(0).id()).isEqualTo(1L);
        verify(centreRepository, never()).saveAndFlush(any());
    }
}
