package com.bloodlink.center.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bloodlink.center.dto.CentreInterneRequest;
import com.bloodlink.center.dto.CentreInterneResponse;
import com.bloodlink.center.entity.Centre;
import com.bloodlink.center.exception.ApiException;
import com.bloodlink.center.repository.CentreRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** Creation et lecture des fiches centre pour l'administrateur [SCRUM-251]. */
class CentreInterneServiceTest {

    private final CentreRepository centres = mock(CentreRepository.class);
    private final CentreInterneService service = new CentreInterneService(centres);

    private static CentreInterneRequest demande() {
        return new CentreInterneRequest(20L, " Centre Fes ", "Avenue Hassan II", "Fes", 34.03, -5.0, "0535000000");
    }

    @Test
    void creeLaFicheAvecLaVille() {
        when(centres.findByUtilisateurId(20L)).thenReturn(Optional.empty());
        when(centres.saveAndFlush(any(Centre.class))).thenAnswer(i -> i.getArgument(0));

        CentreInterneResponse fiche = service.creer(demande());

        assertThat(fiche.utilisateurId()).isEqualTo(20L);
        assertThat(fiche.nom()).isEqualTo("Centre Fes");
        assertThat(fiche.ville()).isEqualTo("Fes");
        assertThat(fiche.latitude()).isEqualTo(34.03);
    }

    @Test
    void refuseUneDeuxiemeFichePourLeMemeCompte() {
        when(centres.findByUtilisateurId(20L)).thenReturn(Optional.of(new Centre()));

        assertThatThrownBy(() -> service.creer(demande())).isInstanceOf(ApiException.class);
        verify(centres, never()).saveAndFlush(any());
    }

    @Test
    void listeLesFichesDemandees() {
        Centre c = new Centre();
        c.setUtilisateurId(20L);
        c.setNom("Centre Fes");
        c.setVille("Fes");
        when(centres.findByUtilisateurIdIn(List.of(20L))).thenReturn(List.of(c));

        assertThat(service.lister(List.of(20L))).extracting(CentreInterneResponse::ville).containsExactly("Fes");
    }

    @Test
    void listeVideSansIds() {
        assertThat(service.lister(List.of())).isEmpty();
        verifyNoInteractions(centres);
    }
}
