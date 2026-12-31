package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.DonneurContactResponse;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.exception.ProfilIntrouvableException;
import com.bloodlink.donor.repository.DonneurRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Coordonnees d'un donneur pour les autres services : par COMPTE ou par PROFIL, sans confusion. */
class ContactDonneurServiceTest {

    private final DonneurRepository repository = mock(DonneurRepository.class);
    private final ContactDonneurService service = new ContactDonneurService(repository);

    /** Profil 5 du compte 17 : les deux numeros sont volontairement differents. */
    static Donneur sara() {
        Donneur d = new Donneur();
        d.setId(5L);
        d.setUtilisateurId(17L);
        d.setNom("Sara");
        d.setEmail("sara@example.com");
        d.setTelephone("+212600123456");
        d.setGroupeSanguin("O-");
        d.setLatitude(33.57);
        d.setLongitude(-7.59);
        d.setPoids(60);
        return d;
    }

    @Test
    @DisplayName("Par compte : on cherche par utilisateurId, jamais par l'id du profil")
    void parCompte() {
        when(repository.findByUtilisateurId(17L)).thenReturn(Optional.of(sara()));

        DonneurContactResponse c = service.parCompte(17L);

        assertEquals(new DonneurContactResponse(5L, 17L, "Sara", "sara@example.com", "+212600123456", "O-"), c);
        verify(repository, never()).findById(any());
    }

    @Test
    @DisplayName("Par profil : on cherche par Donneur.id, jamais par l'id du compte")
    void parProfil() {
        when(repository.findById(5L)).thenReturn(Optional.of(sara()));

        DonneurContactResponse c = service.parProfil(5L);

        assertEquals(17L, c.utilisateurId());
        assertEquals("sara@example.com", c.email());
        verify(repository, never()).findByUtilisateurId(any());
    }

    @Test
    @DisplayName("Le numero du profil n'est pas accepte comme numero de compte (et inversement)")
    void pasDeConfusion() {
        when(repository.findByUtilisateurId(17L)).thenReturn(Optional.of(sara()));
        when(repository.findById(5L)).thenReturn(Optional.of(sara()));
        when(repository.findByUtilisateurId(5L)).thenReturn(Optional.empty());
        when(repository.findById(17L)).thenReturn(Optional.empty());

        assertThrows(ProfilIntrouvableException.class, () -> service.parCompte(5L));
        assertThrows(ProfilIntrouvableException.class, () -> service.parProfil(17L));
    }

    @Test
    @DisplayName("Seulement les champs utiles (minimisation) : ni date de naissance, ni poids, ni position")
    void minimisation() {
        assertEquals(java.util.List.of("donneurId", "utilisateurId", "nom", "email", "telephone", "groupeSanguin"),
                java.util.Arrays.stream(DonneurContactResponse.class.getRecordComponents())
                        .map(java.lang.reflect.RecordComponent::getName).toList());
    }
}
