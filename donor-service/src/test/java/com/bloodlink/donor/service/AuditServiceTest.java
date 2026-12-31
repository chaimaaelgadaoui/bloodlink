package com.bloodlink.donor.service;

import com.bloodlink.donor.dto.AuditPageResponse;
import com.bloodlink.donor.entity.AuditAccesDonneur;
import com.bloodlink.donor.exception.AccesRefuseException;
import com.bloodlink.donor.exception.NonAuthentifieException;
import com.bloodlink.donor.repository.AuditAccesRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests du journal d'audit [SCRUM-109] : ecriture, controle ADMIN, pagination. Sans base ni Spring. */
class AuditServiceTest {

    private final AuditAccesRepository repository = mock(AuditAccesRepository.class);
    private final AuditService service = new AuditService(repository);

    @Test
    @DisplayName("tracer : une ligne par donneur, avec acteur, role, action et date")
    @SuppressWarnings("unchecked")
    void tracerUneLigneParDonneur() {
        service.tracer(42L, "CENTRE", "PROFIL_CONSULTE", "PROFIL", List.of(1L, 2L), null);

        ArgumentCaptor<List<AuditAccesDonneur>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        List<AuditAccesDonneur> lignes = captor.getValue();
        assertEquals(2, lignes.size());
        assertEquals(42L, lignes.get(0).getActeurId());
        assertEquals("CENTRE", lignes.get(0).getActeurRole());
        assertEquals("PROFIL_CONSULTE", lignes.get(0).getAction());
        assertEquals(1L, lignes.get(0).getDonneurId());
        assertEquals(2L, lignes.get(1).getDonneurId());
        assertEquals(lignes.get(0).getDateAcces(), lignes.get(1).getDateAcces());
    }

    @Test
    @DisplayName("tracer : un donneur en double ou nul n'est note qu'une fois / pas du tout")
    @SuppressWarnings("unchecked")
    void tracerSansDoublonsNiNull() {
        service.tracer(null, AuditService.ROLE_SERVICE, "DONNEURS_PROCHES_CONSULTES", "PROFIL",
                Arrays.asList(5L, 5L, null, 6L), null);

        ArgumentCaptor<List<AuditAccesDonneur>> captor = ArgumentCaptor.forClass(List.class);
        verify(repository).saveAll(captor.capture());
        assertEquals(List.of(5L, 6L), captor.getValue().stream().map(AuditAccesDonneur::getDonneurId).toList());
    }

    @Test
    @DisplayName("tracer : aucun donneur, rien n'est ecrit")
    void tracerRienAEcrire() {
        service.tracer(1L, "ADMIN", "X", "PROFIL", List.of(), null);

        verify(repository, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("verifierAdmin : ADMIN accepte, sans identite 401, autre role 403")
    void verifierAdmin() {
        assertDoesNotThrow(() -> service.verifierAdmin("1", "ADMIN"));
        assertThrows(NonAuthentifieException.class, () -> service.verifierAdmin(null, "ADMIN"));
        assertThrows(NonAuthentifieException.class, () -> service.verifierAdmin(" ", "ADMIN"));
        assertThrows(AccesRefuseException.class, () -> service.verifierAdmin("1", "DONNEUR"));
        assertThrows(AccesRefuseException.class, () -> service.verifierAdmin("1", "CENTRE"));
        assertThrows(AccesRefuseException.class, () -> service.verifierAdmin("1", null));
    }

    @Test
    @DisplayName("consulter : page et taille sont bornees (taille 1 a 100, page >= 0), plus recent d'abord")
    @SuppressWarnings("unchecked")
    void consulterBornes() {
        Page<AuditAccesDonneur> vide = new PageImpl<>(List.of());
        when(repository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(vide);

        AuditPageResponse reponse = service.consulter(null, null, null, null, -3, 5000);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).findAll(any(Specification.class), captor.capture());
        assertEquals(0, captor.getValue().getPageNumber());
        assertEquals(AuditService.TAILLE_MAX, captor.getValue().getPageSize());
        assertEquals("dateAcces: DESC,id: DESC", captor.getValue().getSort().toString());
        assertEquals(0, reponse.page());
        assertEquals(AuditService.TAILLE_MAX, reponse.taille());
        assertEquals(0L, reponse.total());
    }

    @Test
    @DisplayName("consulter : les lignes sont renvoyees sans aucune donnee du donneur")
    @SuppressWarnings("unchecked")
    void consulterContenu() {
        AuditAccesDonneur ligne = new AuditAccesDonneur(42L, "CENTRE", "PROFIL_CONSULTE", "PROFIL", 17L,
                null, "AUTORISE", LocalDateTime.of(2026, 12, 2, 10, 0));
        when(repository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(ligne)));

        AuditPageResponse reponse = service.consulter(17L, 42L, null, null, 0, 20);

        assertEquals(1, reponse.contenu().size());
        assertEquals(17L, reponse.contenu().get(0).donneurId());
        assertEquals("CENTRE", reponse.contenu().get(0).acteurRole());
        assertEquals(1L, reponse.total());
    }
}
