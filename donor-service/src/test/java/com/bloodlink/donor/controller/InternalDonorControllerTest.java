package com.bloodlink.donor.controller;

import com.bloodlink.donor.dto.DonneurIdentiteResponse;
import com.bloodlink.donor.entity.Donneur;
import com.bloodlink.donor.repository.DonneurRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Tests de l'endpoint interne compte -> profil donneur [SCRUM-241]. Sans base ni Spring. */
class InternalDonorControllerTest {

    private final DonneurRepository repository = mock(DonneurRepository.class);
    private final InternalDonorController controller = new InternalDonorController(repository);

    @Test
    @DisplayName("Compte avec profil : 200 et id du PROFIL (pas celui du compte)")
    void profilTrouve() {
        Donneur donneur = new Donneur();
        donneur.setId(17L);
        donneur.setUtilisateurId(5L);
        when(repository.findByUtilisateurId(5L)).thenReturn(Optional.of(donneur));

        ResponseEntity<DonneurIdentiteResponse> reponse = controller.parCompte(5L);

        assertEquals(HttpStatus.OK, reponse.getStatusCode());
        assertEquals(17L, reponse.getBody().donneurId());
    }

    @Test
    @DisplayName("Compte sans profil : 404 sans corps")
    void profilAbsent() {
        when(repository.findByUtilisateurId(99L)).thenReturn(Optional.empty());

        ResponseEntity<DonneurIdentiteResponse> reponse = controller.parCompte(99L);

        assertEquals(HttpStatus.NOT_FOUND, reponse.getStatusCode());
        assertNull(reponse.getBody());
    }
}
