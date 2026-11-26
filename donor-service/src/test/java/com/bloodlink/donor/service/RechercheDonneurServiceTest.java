package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.DonneurRechercheResponse;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.repository.DonneurRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Recherche de donneurs par groupes sanguins pour le matching-service [SCRUM-244]. */
class RechercheDonneurServiceTest {

    private final DonneurRepository repository = mock(DonneurRepository.class);
    private final RechercheDonneurService service = new RechercheDonneurService(repository);

    private static Donneur donneur(Long utilisateurId, String groupe) {
        Donneur d = new Donneur();
        d.setUtilisateurId(utilisateurId);
        d.setNom("Donneur test");
        d.setEmail("test" + utilisateurId + "@example.com");
        d.setGroupeSanguin(groupe);
        d.setLatitude(33.57);
        d.setLongitude(-7.59);
        d.setPoids(70);
        d.setDateNaissance(LocalDate.of(1995, 4, 12));
        d.setDateDernierDon(LocalDate.of(2026, 11, 6));
        d.setStatutEligibilite("NON_ELIGIBLE");
        return d;
    }

    @SuppressWarnings("unchecked")
    private List<String> ecrituresCherchees() {
        ArgumentCaptor<List<String>> capture = ArgumentCaptor.forClass(List.class);
        verify(repository).findByGroupeSanguinIn(capture.capture());
        return capture.getValue();
    }

    @Test
    @DisplayName("Critere du ticket : O- et O_NEGATIF donnent la meme recherche (les deux ecritures)")
    void deuxFormatsAcceptes() {
        when(repository.findByGroupeSanguinIn(anyList())).thenReturn(List.of());

        service.rechercherParGroupes(List.of("O-", "O_NEGATIF"));

        assertEquals(List.of("O-", "O_NEGATIF"), ecrituresCherchees());
    }

    @Test
    @DisplayName("Minuscules et espaces acceptes : ' o_positif ' -> O+")
    void minusculesEtEspaces() {
        when(repository.findByGroupeSanguinIn(anyList())).thenReturn(List.of());

        service.rechercherParGroupes(List.of(" o_positif "));

        assertEquals(List.of("O+", "O_POSITIF"), ecrituresCherchees());
    }

    @Test
    @DisplayName("Le + non encode d'une URL (devenu espace) est reconnu : 'AB ' -> AB+")
    void plusDevenuEspace() {
        when(repository.findByGroupeSanguinIn(anyList())).thenReturn(List.of());

        service.rechercherParGroupes(List.of("AB "));

        assertEquals(List.of("AB+", "AB_POSITIF"), ecrituresCherchees());
    }

    @Test
    @DisplayName("Plusieurs groupes a la fois : O- et O+")
    void plusieursGroupes() {
        when(repository.findByGroupeSanguinIn(anyList())).thenReturn(List.of());

        service.rechercherParGroupes(List.of("O-", "O+"));

        assertEquals(List.of("O-", "O_NEGATIF", "O+", "O_POSITIF"), ecrituresCherchees());
    }

    @Test
    @DisplayName("Groupe inconnu (C+) : 400, aucune recherche en base")
    void groupeInconnu() {
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> service.rechercherParGroupes(List.of("C+")));

        assertEquals(400, e.getStatusCode().value());
        verify(repository, never()).findByGroupeSanguinIn(anyList());
    }

    @Test
    @DisplayName("Liste vide ou absente : 400")
    void listeVide() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.rechercherParGroupes(List.of())).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> service.rechercherParGroupes(null)).getStatusCode().value());
    }

    @Test
    @DisplayName("Critere du ticket : chaque resultat contient l'ID du COMPTE et les 7 autres champs")
    void champsDuResultat() {
        when(repository.findByGroupeSanguinIn(anyList())).thenReturn(List.of(donneur(2L, "O-")));

        DonneurRechercheResponse r = service.rechercherParGroupes(List.of("O-")).get(0);

        assertEquals(2L, r.id());
        assertEquals("O-", r.groupeSanguin());
        assertEquals(33.57, r.latitude());
        assertEquals(-7.59, r.longitude());
        assertEquals(LocalDate.of(2026, 11, 6), r.dateDernierDon());
        assertEquals("NON_ELIGIBLE", r.statutEligibilite());
        assertEquals(LocalDate.of(1995, 4, 12), r.dateNaissance());
        assertEquals(70.0, r.poids());
    }

    @Test
    @DisplayName("Un profil sans compte (utilisateurId absent) est ignore")
    void profilSansCompteIgnore() {
        when(repository.findByGroupeSanguinIn(anyList()))
                .thenReturn(List.of(donneur(null, "O-"), donneur(5L, "O-")));

        List<DonneurRechercheResponse> resultat = service.rechercherParGroupes(List.of("O-"));

        assertEquals(1, resultat.size());
        assertEquals(5L, resultat.get(0).id());
    }
}